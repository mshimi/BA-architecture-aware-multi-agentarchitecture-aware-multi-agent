package com.example.demo.email.application;

import com.example.demo.email.external.ContentGateway;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Dresses a plain-text mail body in HTML.
 *
 * <h2>Why the templates stay text</h2>
 * An admin edits what a mail SAYS; how it looks is code. If the stored copy were HTML, one unclosed tag would
 * break the layout, the placeholder validation could no longer tell markup from content, and an admin would
 * need to know that email HTML is 1998 HTML. Instead the text is promoted: blank lines become paragraphs, a
 * line that is nothing but a link becomes a button, and everything else is escaped.
 *
 * <h2>Why it looks like this and not like a web page</h2>
 * Mail clients are not browsers. Outlook renders through Word, Gmail strips {@code <style>} blocks in several
 * contexts, and almost nothing supports flexbox or grid. So: one 600px column, tables for structure, every rule
 * inlined, and a button built from a bordered table cell rather than a styled anchor — the one construct that
 * survives everywhere.
 *
 * <h2>Images are assumed blocked</h2>
 * Most clients do not load remote images until the reader asks. The wordmark is therefore TEXT, always legible;
 * the logo is an enhancement layered on top of it, never the only thing carrying the brand.
 */
@Component
public class HtmlLayout {

    /** A line that is only a URL — rendered as the call to action rather than as a paragraph. */
    private static final Pattern ONLY_A_LINK = Pattern.compile("^\\s*(https?://\\S+)\\s*$");
    private static final Pattern INLINE_LINK = Pattern.compile("(https?://\\S+)");

    private static final String NAVY = "#0a2e42";
    private static final String CORAL = "#ff6b4a";
    private static final String CREAM = "#fdf9f2";
    private static final String INK = "#3f3a35";
    private static final String MUTED = "#7a736c";

    /**
     * The full HTML document for one message.
     *
     * @param plainBody the rendered text body — already substituted, NOT yet escaped
     * @param preheader the inbox preview line; the subject reads well enough and costs no extra translation
     * @param logoUrl   an absolute URL for the wordmark image, or null to render text only
     */
    public String render(String plainBody, String preheader, ContentGateway.Brand brand, String logoUrl) {
        StringBuilder html = new StringBuilder(2048);
        html.append("<!DOCTYPE html><html><head><meta charset=\"utf-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
                .append("<meta name=\"color-scheme\" content=\"light\">")
                .append("</head><body style=\"margin:0;padding:0;background-color:").append(CREAM)
                .append(";font-family:-apple-system,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;\">");

        // The preview line clients show beside the subject. Hidden in the body, so it must not take height.
        html.append("<div style=\"display:none;max-height:0;overflow:hidden;opacity:0;\">")
                .append(escape(preheader)).append("</div>");

        html.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" bgcolor=\"").append(CREAM).append("\" ")
                .append("style=\"background-color:").append(CREAM).append(";padding:24px 12px;\"><tr><td align=\"center\">")
                .append("<table role=\"presentation\" width=\"600\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" ")
                .append("bgcolor=\"#ffffff\" style=\"width:100%;max-width:600px;background-color:#ffffff;border-radius:14px;")
                .append("border:1px solid #ece3d6;overflow:hidden;\">");

        // ── header ──
        html.append("<tr><td bgcolor=\"").append(NAVY).append("\" style=\"background-color:").append(NAVY).append(";padding:22px 28px;\">");
        if (logoUrl != null && !logoUrl.isBlank()) {
            html.append("<img src=\"").append(escape(logoUrl)).append("\" alt=\"")
                    .append(escape(brand.tradingName()))
                    .append("\" height=\"28\" style=\"height:28px;display:block;border:0;\">");
        } else {
            html.append("<div style=\"color:#ffffff;font-size:19px;font-weight:700;letter-spacing:-0.01em;\">")
                    .append(escape(brand.tradingName())).append("</div>");
        }
        if (brand.tagline() != null && !brand.tagline().isBlank()) {
            html.append("<div style=\"color:rgba(255,255,255,.72);font-size:12px;margin-top:5px;\">")
                    .append(escape(brand.tagline())).append("</div>");
        }
        html.append("</td></tr>");

        // ── body ──
        html.append("<tr><td style=\"padding:28px;color:").append(INK)
                .append(";font-size:15px;line-height:1.6;\">")
                .append(blocks(plainBody))
                .append("</td></tr>");

        // ── footer ──
        html.append("<tr><td bgcolor=\"").append(CREAM).append("\" style=\"background-color:").append(CREAM).append(";padding:18px 28px;border-top:1px solid #ece3d6;")
                .append("color:").append(MUTED).append(";font-size:12px;line-height:1.6;\">");
        if (notBlank(brand.supportEmail())) {
            html.append("Questions? <a href=\"mailto:").append(escape(brand.supportEmail()))
                    .append("\" style=\"color:").append(CORAL).append(";\">")
                    .append(escape(brand.supportEmail())).append("</a>");
            if (notBlank(brand.phone())) {
                html.append(" &middot; ").append(escape(brand.phone()));
            }
            html.append("<br>");
        }
        html.append(escape(brand.legalName()));
        html.append("</td></tr>");

        html.append("</table></td></tr></table></body></html>");
        return html.toString();
    }

    /** Text → paragraphs, with a link-only line promoted to a button. */
    private String blocks(String plainBody) {
        StringBuilder out = new StringBuilder();
        for (String block : plainBody.strip().split("\\n\\s*\\n")) {
            String trimmed = block.strip();
            if (trimmed.isEmpty()) {
                continue;
            }
            Matcher onlyLink = ONLY_A_LINK.matcher(trimmed);
            if (onlyLink.matches()) {
                out.append(button(onlyLink.group(1)));
            } else {
                out.append("<p style=\"margin:0 0 14px;\">").append(linkify(trimmed)).append("</p>");
            }
        }
        return out.toString();
    }

    /**
     * The call to action. A bordered table cell rather than a styled {@code <a>}: Outlook ignores padding on an
     * anchor, which turns a button into underlined text at exactly the moment it matters most.
     */
    private String button(String url) {
        String safe = escape(url);
        return "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"margin:6px 0 20px;\">"
                + "<tr><td align=\"center\" bgcolor=\"" + CORAL + "\" style=\"background-color:" + CORAL + ";border-radius:999px;\">"
                + "<a href=\"" + safe + "\" style=\"display:inline-block;padding:13px 30px;color:#ffffff;"
                + "font-size:15px;font-weight:600;text-decoration:none;\">Continue</a></td></tr>"
                + "<tr><td style=\"padding-top:8px;font-size:11px;color:" + MUTED + ";word-break:break-all;\">"
                + safe + "</td></tr></table>";
    }

    /** Escapes the text, then turns any URL inside it into a link — in that order, so a URL cannot inject. */
    private static String linkify(String text) {
        String escaped = escape(text).replace("\n", "<br>");
        Matcher matcher = INLINE_LINK.matcher(escaped);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String url = matcher.group(1);
            matcher.appendReplacement(out, Matcher.quoteReplacement(
                    "<a href=\"" + url + "\" style=\"color:" + CORAL + ";\">" + url + "</a>"));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /**
     * The whole reason this class escapes anything: {@code {excerpt}} is text a CUSTOMER typed into a support
     * ticket, and {@code {pickupPoint}} comes from editable content. In a plain-text mail that is harmless; in
     * an HTML one it is markup injected into a message we send in our own name.
     */
    static String escape(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(text.length() + 16);
        for (char c : text.toCharArray()) {
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    /** Kept for the tests that assert paragraph/button shaping without a brand. */
    List<String> blockList(String plainBody) {
        return List.of(blocks(plainBody).split("(?=<p |<table )"));
    }
}
