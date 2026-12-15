package com.example.demo.media.internal.infrastructure;

import com.example.demo.media.internal.domain.VideoPosterExtractor;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.channels.SeekableByteChannel;
import java.util.Optional;
import java.util.Set;
import javax.imageio.ImageIO;
import org.jcodec.api.FrameGrab;
import org.jcodec.common.model.Picture;
import org.jcodec.common.model.Size;
import org.jcodec.containers.mp4.MP4Util;
import org.jcodec.containers.mp4.boxes.MovieBox;
import org.jcodec.containers.mp4.boxes.TrakBox;
import org.jcodec.scale.AWTUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * {@link VideoPosterExtractor} backed by JCodec (pure Java, no native deps — matching the module's Thumbnailator
 * image path). Grabs a frame ~1s in (a fallback to the first frame for very short clips), which typically avoids
 * an opening fade-to-black, and encodes it as JPEG.
 *
 * <p>JCodec decodes H.264 in MP4/MOV containers. WebM (VP8/VP9) is not decodable here — those return empty, so
 * the video still uploads and an admin can attach a cover manually. The tech is isolated behind the port: swap
 * this adapter for an FFmpeg-based one to cover every format without touching the rest of the module.
 *
 * <p>Reads happen <strong>through the seekable channel it is given</strong>, so only the regions the demuxer
 * actually touches are ever transferred: the container index, then the frames around the requested moment. Nothing
 * is copied anywhere first — which matters because the index can be at either end of an MP4 (a phone recording puts
 * it last), so "read the first N bytes" is not a substitute, and spooling the whole video would mean holding a
 * hundred megabytes to produce one thumbnail.
 *
 * <p><strong>Untrusted input:</strong> before any frame is decoded, the container's <em>metadata</em> is parsed
 * and rejected if it declares an absurd raster or track count — the upload byte cap does not bound what a frame
 * decode would allocate (a tiny MP4 can declare a multi-gigabyte frame). And because a crafted file can still
 * drive large allocations inside the decoder, the safety net catches {@link Throwable} — an
 * {@link OutOfMemoryError} degrades to "no poster" instead of silently killing the executor thread.
 */
@Component
class JCodecVideoPosterExtractor implements VideoPosterExtractor {

    private static final Logger log = LoggerFactory.getLogger(JCodecVideoPosterExtractor.class);

    private static final Set<String> DECODABLE_MIMES = Set.of("video/mp4", "video/quicktime");
    private static final double PREFERRED_SECOND = 1.0;
    private static final String OUTPUT_FORMAT = "jpg";
    private static final String OUTPUT_MIME = "image/jpeg";

    /** Upper bound on the declared frame raster — mirrors the image side's decode budget (~40 MP). */
    static final long MAX_FRAME_PIXELS = 40_000_000L;

    /** Upper bound on container tracks; real phone/camera files carry 2-4, a bomb can declare thousands. */
    static final int MAX_TRACKS = 16;

    @Override
    public boolean supports(String mimeType) {
        return mimeType != null && DECODABLE_MIMES.contains(mimeType);
    }

    @Override
    public Optional<Poster> extractPoster(SeekableByteChannel video, String mimeType) {
        if (!supports(mimeType)) {
            return Optional.empty(); // e.g. WebM — not decodable by JCodec; caller degrades gracefully
        }

        try {
            JCodecChannel channel = new JCodecChannel(video);

            if (!containerWithinBudget(channel)) {
                log.warn("video poster: rejecting a {} upload whose container declares an absurd raster or "
                        + "track count (decode-bomb guard)", mimeType);
                return Optional.empty();
            }

            // The budget check consumed part of the channel looking for the index; rewind so the grabber starts
            // from a known offset rather than wherever the parse happened to stop.
            channel.setPosition(0);

            Picture frame = grabFrame(channel);
            BufferedImage image = AWTUtil.toBufferedImage(frame);

            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            if (!ImageIO.write(image, OUTPUT_FORMAT, buffer)) {
                return Optional.empty();
            }
            return Optional.of(new Poster(buffer.toByteArray(), OUTPUT_MIME));
        } catch (Throwable t) {
            // Any decode/IO failure is non-fatal — the video keeps no auto-cover. Deliberately Throwable:
            // a crafted file can still push the decoder into an OutOfMemoryError, and swallowing it here
            // (after the frame reference is out of scope) beats losing the executor thread silently.
            log.error("video poster: frame extraction failed for a {} upload", mimeType, t);
            return Optional.empty();
        }
    }

    /**
     * Parse only the container metadata (the {@code moov} atom — no frame data) and check the declared
     * video raster and track count against {@link #withinDecodeBudget}. A file JCodec cannot even parse
     * a movie box from is rejected here rather than handed to the frame grabber.
     */
    private static boolean containerWithinBudget(org.jcodec.common.io.SeekableByteChannel channel) throws Exception {
        MovieBox movie = MP4Util.parseMovieChannel(channel);
        if (movie == null) {
            return false;
        }
        TrakBox videoTrack = movie.getVideoTrack();
        if (videoTrack == null) {
            return false;
        }
        Size coded = videoTrack.getCodedSize();
        return withinDecodeBudget(coded == null ? 0 : coded.getWidth(),
                coded == null ? 0 : coded.getHeight(),
                movie.getTracks().length);
    }

    /** The pure budget policy — package-private so the guard is unit-testable without crafting an MP4. */
    static boolean withinDecodeBudget(int width, int height, int trackCount) {
        return width > 0 && height > 0
                && (long) width * height <= MAX_FRAME_PIXELS
                && trackCount > 0 && trackCount <= MAX_TRACKS;
    }

    private static Picture grabFrame(org.jcodec.common.io.SeekableByteChannel channel) throws Exception {
        FrameGrab grab = FrameGrab.createFrameGrab(channel);
        try {
            return grab.seekToSecondPrecise(PREFERRED_SECOND).getNativeFrame();
        } catch (Exception beyondClipLength) {
            // Clip shorter than the preferred offset — take the very first frame instead.
            return grab.seekToSecondPrecise(0.0).getNativeFrame();
        }
    }
}
