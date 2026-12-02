package com.pluzenergia.visits.platform.scheduling.domain.model.commands;

import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.PhotoReviewStatus;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.PhotoType;

public record RegisterPhotoEvidenceCommand(Long appointmentId, PhotoType type, PhotoReviewStatus reviewStatus,
                                           String url, String note) { }
