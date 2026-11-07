package com.rajkumarpanda.agents.chat;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rajkumarpanda.agents.core.PendingRefund;
import com.rajkumarpanda.agents.core.RefundService;

/**
 * The human side of the loop. DEMO ONLY: anyone can call these endpoints
 * until Chapter 19 protects them with Spring Security.
 */
@RestController
@RequestMapping("/api/staff/refunds")
class StaffController {

    private final RefundService refunds;

    StaffController(RefundService refunds) {
        this.refunds = refunds;
    }

    @GetMapping
    List<PendingRefund> pending() {
        return refunds.pending();
    }

    @PostMapping("/{id}/approve")
    void approve(@PathVariable Long id,
            @RequestHeader("X-Staff-Name") String staff) {
        refunds.approve(id, staff);
    }

    @PostMapping("/{id}/reject")
    void reject(@PathVariable Long id,
            @RequestHeader("X-Staff-Name") String staff) {
        refunds.reject(id, staff);
    }
}
