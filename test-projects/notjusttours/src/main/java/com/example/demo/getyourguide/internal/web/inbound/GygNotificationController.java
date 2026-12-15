package com.example.demo.getyourguide.internal.web.inbound;

import com.example.demo.getyourguide.internal.web.inbound.request.GygRequestParser;
import com.example.demo.getyourguide.internal.web.inbound.request.NotificationRequest;
import com.example.demo.getyourguide.internal.web.inbound.response.GygResponse;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code POST <base>/1/notify/} — GetYourGuide's webhook. With the domain layer removed there is no product
 * state to flip any more: every notification — {@code PRODUCT_DEACTIVATION} included — is logged and
 * acknowledged, which also keeps the hardcoded self-test products alive through the portal's webhook test.
 * A webhook is never the place to argue.
 */
@RestController
// mounted on the production root AND the portal testing configuration root (collapses to one when equal)
@RequestMapping({"${app.getyourguide.base-path:}/1", "${app.getyourguide.test.base-path:${app.getyourguide.base-path:}}/1"})
class GygNotificationController {

    private static final Logger log = LoggerFactory.getLogger(GygNotificationController.class);

    @PostMapping({"/notify/", "/notify"})
    GygResponse notify(@RequestBody NotificationRequest request) {
        var data = GygRequestParser.requireData(request.getData());
        if (data.getProductDetails() != null) {
            log.warn("GetYourGuide notification {} for product {} (option {}) acknowledged: {}",
                    data.getNotificationType(), data.getProductDetails().getProductId(),
                    data.getProductDetails().getGygTourOptionId(), data.getDescription());
        } else {
            log.info("GetYourGuide notification of type {} acknowledged: {}",
                    data.getNotificationType(), data.getDescription());
        }
        return GygResponse.ok(Map.of());
    }
}
