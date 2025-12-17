package com.glr.codingplatform.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LeaderboardEntryDto {
    private UUID userId;
    private Long totalSubmissions;
    private Long acceptedCount;
    private BigDecimal bestTime;
    private Long bestMemory;
    private Integer rank; // Calculated rank
}

