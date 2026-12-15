package com.example.demo.content.internal.domain.pages.companypage;

import com.example.demo.content.internal.domain.pages.Page;
import com.example.demo.content.internal.domain.pages.Section;
import java.util.List;

/**
 * Company details — <strong>not a storefront page</strong>. There is no {@code /company} route and there never will
 * be; this is a settings record that borrows the page machinery so the details get an admin editor, image uploads,
 * translations, versioning and cache revalidation for free, instead of a bespoke settings module.
 *
 * <p>It holds the facts that appear in many places and must agree everywhere: the identity and logos, the contact
 * addresses and numbers, the registered address, and the statutory registration details. Change the phone number
 * once here and the contact page, the footer, the terms and the imprint all follow — which is the point.
 *
 * <p>Because it rides the normal page pipeline it is served by {@code GET /api/frontend/pages} alongside the real
 * pages, so the storefront reads it exactly like any other content. Keeping it a page rather than a new module also
 * means the {@code /api/admin/pages/company/images} endpoint already handles the two logo uploads.
 */
public final class CompanyPage extends Page {

    public static final String KEY = "company";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public List<Section> sections() {
        return List.of(CompanyIdentity.defaults(), CompanyContact.defaults(), CompanySocials.defaults(),
                CompanyAddress.defaults(), CompanyRegistration.defaults(), CompanyStats.defaults(),
                CompanyTrust.defaults());
    }
}
