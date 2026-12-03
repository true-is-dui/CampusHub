package com.campushub.evaluation.dto;

import com.campushub.pickup.enums.PickupParticipantRole;

public record RatingCounts(PickupParticipantRole role, int positiveCount,
                           int neutralCount, int negativeCount) {
}
