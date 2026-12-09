package com.teample.controller;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.teample.service.*;
import com.teample.repository.PaymentRecordRepository;
import com.teample.service.payment.TossPaymentsClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
@RestController
public class PaymentWebhookController {
    private final String key;
    private final PaymentRecordRepository payments;
    private final TossPaymentsClient toss;
    private final RefundService refunds;
    private final SubscriptionStore store;
    private final PaymentWebhookEvents webhookEvents;
    private final ServiceEvents events;
    public PaymentWebhookController(@Value("${payments.toss.webhook-secret:}") String key,PaymentRecordRepository payments,TossPaymentsClient toss,RefundService refunds,SubscriptionStore store,PaymentWebhookEvents webhookEvents,ServiceEvents events) {
        this.key=key; this.payments=payments; this.toss=toss; this.refunds=refunds; this.store=store; this.webhookEvents=webhookEvents; this.events=events;
    }
    @PostMapping("/api/payments/webhook") public void receive(@RequestBody String body,
            @RequestHeader("tosspayments-webhook-transmission-time") String time,
            @RequestHeader("tosspayments-webhook-signature") String signature) throws Exception {
        if(key.isBlank()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        if(body.length()>131072) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
        if(!valid(body,time,signature)) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        var json=new ObjectMapper().readTree(body);
        String type=json.path("eventType").asText("UNKNOWN");
        String eventKey=json.path("eventId").asText("");
        if(eventKey.isBlank()) eventKey=RuntimeLock.hash(body);
        String order=json.path("data").path("orderId").asText("");
        if(!webhookEvents.begin(eventKey,type,order.isBlank()?null:order)) return;
        try {
            if(!"PAYMENT_STATUS_CHANGED".equals(type)) { webhookEvents.finish(eventKey,"IGNORED","Unsupported event type"); return; }
            var payment=payments.findByOrderId(order).orElse(null);
            if(payment==null) {
                webhookEvents.finish(eventKey,"UNKNOWN_ORDER","No matching local order");
                events.emit("unknown-webhook:"+eventKey,null,"PAYMENT_WEBHOOK","Unknown payment order requires operator review.");
                return;
            }
            // Always fetch canonical provider state; webhook payload order cannot roll local status backward.
            var remote=toss.findByOrderId(order); RefundService.verify(payment,remote);
            if("CANCELED".equals(remote.status())) refunds.applyCancellation(payment.getId(),"toss-webhook");
            else if(remote.isDone() && "PENDING".equals(payment.getStatus())) store.completeApproval(payment,remote);
            webhookEvents.finish(eventKey,"PROCESSED",remote.status());
        } catch(RuntimeException e) {
            webhookEvents.finish(eventKey,"RETRYABLE",e.getClass().getSimpleName());
            throw e;
        }
    }
    boolean valid(String body,String time,String signatures) {
        try {
            if(Math.abs(Duration.between(Instant.parse(time),Instant.now()).toSeconds())>300) return false;
            Mac mac=Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(java.util.HexFormat.of().parseHex(key),"HmacSHA256"));
            byte[] expected=mac.doFinal((body+":"+time).getBytes(StandardCharsets.UTF_8));
            for(String part:signatures.split(",")) {
                String candidate=part.trim(); if(candidate.startsWith("v1:") && java.security.MessageDigest.isEqual(expected,Base64.getDecoder().decode(candidate.substring(3)))) return true;
            }
        } catch(Exception ignored) { }
        return false;
    }
}
