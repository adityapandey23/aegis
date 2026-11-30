package com.example.alert_service.adapter.in.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.alert_service.application.service.ReceiveAlertService;
import com.example.alert_service.domain.exception.AlertDeliveryUnconfirmedException;
import com.example.alert_service.domain.model.RawAlertDelivery;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AlertWebhookControllerTest {
    private final List<RawAlertDelivery> published = new ArrayList<>();
    private boolean bufferDown = false;

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AlertWebhookController(new ReceiveAlertService(
                    delivery -> {
                        if (bufferDown) {
                            throw new AlertDeliveryUnconfirmedException(new RuntimeException("kafka down"));
                        }
                        published.add(delivery);
                    },
                    Set.of("prometheus"),
                    Clock.systemUTC())))
            .build();

    @Test
    void acceptsKnownSourceWithNativeBody() throws Exception {
        mvc.perform(post("/v1/webhook/prometheus")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"alerts\": []}"))
                .andExpect(status().isAccepted());

        assertEquals(1, published.size());
        assertEquals("prometheus", published.getFirst().source());
        assertEquals("{\"alerts\":[]}", published.getFirst().payload().toString());
    }

    @Test
    void rejectsUnknownSource() throws Exception {
        mvc.perform(post("/v1/webhook/zabbix")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void returns503WithRetryAfterWhenBufferUnavailable() throws Exception {
        bufferDown = true;

        mvc.perform(post("/v1/webhook/prometheus")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().exists("Retry-After"));
    }
}
