package com.campushub.pickup.task;

import com.campushub.pickup.service.PickupService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PickupExpiryTask {
    private final PickupService pickupService;

    @Scheduled(cron = "${campushub.pickup.expiry-cron:*/30 * * * * *}")
    public void cancelExpiredPickups() {
        pickupService.cancelExpiredPickups();
    }
}
