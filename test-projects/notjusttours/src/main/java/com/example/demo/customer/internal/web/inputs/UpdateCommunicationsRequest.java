package com.example.demo.customer.internal.web.inputs;

import com.example.demo.customer.ContactChannel;
import com.example.demo.customer.MessageCategory;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Body for {@code PATCH /api/customer/profile/communications} — what the customer wants to receive, and how.
 *
 * <p><strong>Replaces both lists wholesale.</strong> A category absent from {@code categories} is switched
 * off; a channel absent from {@code channels} is no longer allowed. This is what a settings form submits.
 *
 * <p>Three things are rejected outright rather than quietly corrected, because each means the caller believes
 * something untrue and would otherwise be told "saved" while the server did something else:
 * <ul>
 *   <li>enabling a marketing category with no standing consent — the aggregate would silently drop it;</li>
 *   <li>removing {@code EMAIL} from the channel list — it cannot be switched off;</li>
 *   <li>listing a channel twice — the order is the customer's preference, so a duplicate has no meaning.</li>
 * </ul>
 *
 * <p>{@link MessageCategory#BOOKING_UPDATES} is the one exception: it is forced on rather than rejected when
 * omitted. A client that leaves it out is not making a claim about it — it is not a switch — and failing the
 * whole request over a field nobody can change would be obstructive.
 *
 * <p>A class rather than a record so it can carry the {@code @AssertTrue} cross-field checks.
 */
public class UpdateCommunicationsRequest {

    /**
     * The categories to allow. Marketing ones ({@link MessageCategory#consentRequired()}) may only appear
     * while a marketing consent is standing — that check needs the stored profile, so it lives in the use
     * case rather than here, and answers {@code 400} the same way these do.
     */
    @NotNull(message = "categories is required")
    private Set<MessageCategory> categories;

    /**
     * The channels to allow, <strong>in preference order</strong>: first is the one to try first. Must contain
     * {@code EMAIL} — every account has an address and transactional mail rides it.
     */
    @NotEmpty(message = "channels must not be empty")
    private List<ContactChannel> channels;

    public Set<MessageCategory> categories() {
        return categories;
    }

    public void setCategories(Set<MessageCategory> categories) {
        this.categories = categories;
    }

    public List<ContactChannel> channels() {
        return channels;
    }

    public void setChannels(List<ContactChannel> channels) {
        this.channels = channels;
    }

    @AssertTrue(message = "channels must include EMAIL; it cannot be switched off")
    boolean isEmailPresent() {
        return channels == null || channels.contains(ContactChannel.EMAIL);
    }

    @AssertTrue(message = "channels must not repeat a channel")
    boolean isChannelsDistinct() {
        return channels == null || new HashSet<>(channels).size() == channels.size();
    }

    /** Whether the customer asked for this category, with the un-switchable one forced on. */
    public boolean wants(MessageCategory category) {
        return category == MessageCategory.BOOKING_UPDATES
                || (categories != null && categories.contains(category));
    }
}
