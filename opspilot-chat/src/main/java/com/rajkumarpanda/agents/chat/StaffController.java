package com.rajkumarpanda.agents.chat;

import java.security.Principal;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rajkumarpanda.agents.core.PendingRefund;
import com.rajkumarpanda.agents.core.RefundService;

/**
 * The human side of the loop. Staff only (Chapter 19); the approver is
 * the signed-in staff member, not a name the caller types.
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
            Principal staff) {
        refunds.approve(id, staff.getName());
    }

    @PostMapping("/{id}/reject")
    void reject(@PathVariable Long id,
            Principal staff) {
        refunds.reject(id, staff.getName());
    }
}
