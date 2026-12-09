package com.teample.controller;
import com.teample.entity.RefundRecord;
import com.teample.security.OperatorAccess;
import com.teample.service.RefundService;
import com.teample.service.SubscriptionService;
import com.teample.service.SubscriptionStore;
import com.teample.service.OperationsService;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
@RestController @RequiredArgsConstructor
public class PaymentOperationsController {
    private final RefundService refunds;
    private final SubscriptionService subscriptions;
    private final SubscriptionStore store;
    private final OperationsService operations;
    private final OperatorAccess access;
    public record RefundRequest(@NotBlank @Size(max=200) String reason) {}
    @PostMapping("/api/admin/payments/{id}/refund") public RefundRecord refund(@PathVariable String id,@Valid @RequestBody RefundRequest body,HttpServletRequest request) {
        return refunds.refund(id,access.require(request),body.reason());
    }
    @GetMapping("/api/admin/refunds") public List<RefundRecord> all(HttpServletRequest request) { access.require(request); return refunds.list(null); }
    @GetMapping("/api/me/refunds") public List<RefundRecord> mine(HttpServletRequest request) { return refunds.list(access.user(request).authUserId()); }
    @GetMapping("/api/admin/payments/pending") public List<com.teample.entity.PaymentRecord> pending(HttpServletRequest request) {
        access.require(request); return store.stalePending(java.time.LocalDateTime.now().minusHours(1));
    }
    @PostMapping("/api/admin/payments/{id}/reconcile") public void reconcile(@PathVariable String id,HttpServletRequest request) {
        String actor=access.require(request);
        try { boolean done=subscriptions.reconcilePendingPayment(id); operations.audit(actor,"PAYMENT_RECONCILE",id,done?"DONE":"STILL_UNRESOLVED"); }
        catch(RuntimeException e) { operations.audit(actor,"PAYMENT_RECONCILE",id,"FAILED"); throw e; }
    }
}
