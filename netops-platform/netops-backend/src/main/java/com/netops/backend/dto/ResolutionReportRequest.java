package com.netops.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** Submitted by the supervisor via the Android app when an incident is cleared */
@Getter
@Setter
public class ResolutionReportRequest {

    @NotNull
    private Long incidentId;

    @NotBlank
    private String resolutionNotes;

    private String rootCauseConfirmed;
}
