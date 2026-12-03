package com.campushub.evaluation;

import com.campushub.pickup.PickupParticipantRole;

public record RatingCounts(PickupParticipantRole role, int positiveCount,
                           int neutralCount, int negativeCount) {
}
