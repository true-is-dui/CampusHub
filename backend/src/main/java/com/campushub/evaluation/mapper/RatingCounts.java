package com.campushub.evaluation.mapper;

import com.campushub.pickup.PickupParticipantRole;

public record RatingCounts(PickupParticipantRole role, int positiveCount,
                           int neutralCount, int negativeCount) {
}
