package com.teample.controller;
import com.teample.service.PrivacyRequestService;
import com.teample.service.OperationsService;
import com.teample.security.OperatorAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
@RestController @RequiredArgsConstructor
public class PrivacyOperationsController {
    private final OperatorAccess access;
    private final PrivacyRequestService service;
    private final OperationsService operations;
    public record Redaction(@NotBlank String minutesId,@NotBlank @Size(min=2,max=1000) String find,@NotNull @Size(max=1000) String replacement,boolean deleteRecording) {}
    public record Suspension(boolean suspended,@NotBlank @Size(max=500) String reason) {}
    @PostMapping("/api/admin/support/{id}/redact") public void redact(@PathVariable String id,@Valid @RequestBody Redaction body,HttpServletRequest request) {
        String actor=access.require(request);
        try { service.redact(id,body.minutesId(),actor,body.find(),body.replacement(),body.deleteRecording()); }
        catch(RuntimeException e) { operations.audit(actor,"PRIVACY_REDACTION",id,"FAILED","Privacy request processing failed"); throw e; }
    }
    @PostMapping("/api/admin/users/{id}/suspension") public void suspend(@PathVariable String id,@Valid @RequestBody Suspension body,HttpServletRequest request) {
        String actor=access.require(request);
        try { service.suspension(id,actor,body.suspended(),body.reason()); }
        catch(RuntimeException e) { operations.audit(actor,"ACCOUNT_SUSPENSION",id,"FAILED",body.reason()); throw e; }
    }
}
