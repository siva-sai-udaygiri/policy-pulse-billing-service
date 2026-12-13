package com.policypulse.billing.controller;

import org.springframework.security.access.prepost.PreAuthorize;

import com.policypulse.billing.dto.CreatePremiumPaymentRequest;
import com.policypulse.billing.dto.PremiumPaymentResponse;
import com.policypulse.billing.dto.ProcessPaymentRequest;
import com.policypulse.billing.dto.UpdatePaymentStatusRequest;
import com.policypulse.billing.service.PremiumPaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/payments")
@PreAuthorize("denyAll()")
public class PremiumPaymentController {

    private final PremiumPaymentService premiumPaymentService;

    public PremiumPaymentController(
            PremiumPaymentService premiumPaymentService
    ) {
        this.premiumPaymentService = premiumPaymentService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','BILLING_MANAGER')")
    public ResponseEntity<PremiumPaymentResponse> createPayment(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreatePremiumPaymentRequest request) {

        PremiumPaymentResponse response =
                premiumPaymentService.createPayment(idempotencyKey, request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','POLICY_MANAGER','BILLING_MANAGER','SUPPORT','READ_ONLY') or hasRole('SERVICE_AI_READ')")
    public ResponseEntity<PremiumPaymentResponse> getPaymentById(
            @PathVariable Long id
    ) {

        PremiumPaymentResponse response =
                premiumPaymentService.getPaymentById(id);

        return ResponseEntity.ok(response);
    }
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','POLICY_MANAGER','BILLING_MANAGER','SUPPORT','READ_ONLY')")
    public ResponseEntity<List<PremiumPaymentResponse>> getPaymentsByPolicyId(
            @RequestParam Long policyId
    ) {
        return ResponseEntity.ok(
                premiumPaymentService.getPaymentsByPolicyId(policyId)
        );
    }
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PremiumPaymentResponse> updatePaymentStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdatePaymentStatusRequest request
    ) {

        return ResponseEntity.ok(
                premiumPaymentService.updatePaymentStatus(id, request)
        );
    }
    @PostMapping("/{id}/retry")
    @PreAuthorize("hasAnyRole('ADMIN','BILLING_MANAGER')")
    public ResponseEntity<PremiumPaymentResponse> retryPayment(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                premiumPaymentService.retryPayment(id)
        );
    }
    @PostMapping("/{id}/process")
    @PreAuthorize("hasAnyRole('ADMIN','BILLING_MANAGER')")
    public ResponseEntity<PremiumPaymentResponse> processPayment(
            @PathVariable Long id,
            @Valid @RequestBody ProcessPaymentRequest request) {

        return ResponseEntity.ok(
                premiumPaymentService.processPayment(
                        id,
                        request.paymentMethodId()
                )
        );
    }
}