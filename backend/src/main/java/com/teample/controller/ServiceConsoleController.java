package com.teample.controller;
import com.teample.service.*;
import com.teample.entity.*;
import com.teample.security.OperatorAccess;
import com.teample.security.SupabaseAuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
@RestController @RequiredArgsConstructor
public class ServiceConsoleController {
    private final OperatorAccess access;
    private final SupportService support;
    private final ServiceEvents events;
    private final AiUsageService usage;
    private final SupabaseAuthService auth;
    private final OperationsService operations;
    public record TicketRequest(@NotBlank String category,@NotBlank @Size(max=2000) String subject,@NotBlank @Size(max=10000) String message) {}
    public record TicketUpdate(@NotBlank String status,@Size(max=10000) String reply) {}
    @PostMapping("/api/me/support") public SupportTicket create(@Valid @RequestBody TicketRequest body,HttpServletRequest request) {
        return support.create(access.user(request).authUserId(),body.category(),body.subject(),body.message());
    }
    @GetMapping("/api/me/support") public List<SupportTicket> mine(HttpServletRequest request) { return support.list(access.user(request).authUserId()); }
    @PostMapping("/api/me/support/{id}/verify-identity") public void verifyPrivacyIdentity(@PathVariable String id,HttpServletRequest request) {
        auth.requireRecentVerification(request);
        support.verifyPrivacyIdentity(id,access.user(request).authUserId());
    }
    @GetMapping("/api/admin/support") public List<SupportTicket> all(HttpServletRequest request) { access.require(request); return support.list(null); }
    @PutMapping("/api/admin/support/{id}") public SupportTicket reply(@PathVariable String id,@Valid @RequestBody TicketUpdate body,HttpServletRequest request) {
        String actor=access.require(request);
        try { return support.update(id,actor,body.status(),body.reply()); }
        catch(RuntimeException e) { operations.audit(actor,"SUPPORT_UPDATE",id,"FAILED"); throw e; }
    }
    @GetMapping("/api/me/notifications") public List<ServiceEvent> notifications(HttpServletRequest request) { return events.list(access.user(request).authUserId()); }
    @PostMapping("/api/me/notifications/{id}/read") public void read(@PathVariable String id,HttpServletRequest request) { events.read(id,access.user(request).authUserId()); }
    @GetMapping("/api/me/ai-usage") public List<AiUsage> usage(HttpServletRequest request) { return usage.list(access.user(request).authUserId()); }
    @GetMapping("/api/admin/ai-usage") public List<AiUsage> allUsage(HttpServletRequest request) { access.require(request); return usage.list(null); }
}
