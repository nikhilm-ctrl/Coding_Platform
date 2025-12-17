package com.glr.codingplatform.service;

import com.glr.codingplatform.dto.LeaderboardEntryDto;
import com.glr.codingplatform.dto.LeaderboardResponse;
import com.glr.codingplatform.repository.SubmissionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LeaderboardService {

    private final SubmissionRepository submissionRepository;

    public LeaderboardResponse getLeaderboard(int page, int size, String sortBy, UUID problemId) {
        log.debug("Getting leaderboard - page: {}, size: {}, sortBy: {}, problemId: {}", 
                page, size, sortBy, problemId);

        // Validate and set defaults
        page = Math.max(0, page);
        size = Math.min(Math.max(1, size), 100); // Max 100 per page

        // Determine sort direction and field
        Sort.Direction direction = Sort.Direction.DESC;
        String sortField = "acceptedCount"; // Default sort by accepted count

        if (sortBy != null && !sortBy.isEmpty()) {
            switch (sortBy.toLowerCase()) {
                case "acceptedcount":
                case "accepted_count":
                    sortField = "acceptedCount";
                    break;
                case "totalsubmissions":
                case "total_submissions":
                    sortField = "totalSubmissions";
                    break;
                case "besttime":
                case "best_time":
                    sortField = "bestTime";
                    direction = Sort.Direction.ASC; // Lower time is better
                    break;
                case "bestmemory":
                case "best_memory":
                    sortField = "bestMemory";
                    direction = Sort.Direction.ASC; // Lower memory is better
                    break;
            }
        }

        // Create pageable (Note: Native query pagination needs special handling)
        Pageable pageable = PageRequest.of(page, size);

        // Execute native query for leaderboard data
        Page<Object[]> leaderboardData;
        if (problemId != null) {
            leaderboardData = submissionRepository.getLeaderboardDataByProblem(problemId, pageable);
        } else {
            leaderboardData = submissionRepository.getLeaderboardData(pageable);
        }

        // Transform results to DTOs
        List<LeaderboardEntryDto> entries = new ArrayList<>(leaderboardData.getContent().stream()
                .map(row -> {
                    UUID userId = (UUID) row[0];
                    Long totalSubmissions = ((Number) row[1]).longValue();
                    Long acceptedCount = ((Number) row[2]).longValue();
                    BigDecimal bestTime = row[3] != null ? (BigDecimal) row[3] : null;
                    Long bestMemory = row[4] != null ? ((Number) row[4]).longValue() : null;

                    return LeaderboardEntryDto.builder()
                            .userId(userId)
                            .totalSubmissions(totalSubmissions)
                            .acceptedCount(acceptedCount)
                            .bestTime(bestTime)
                            .bestMemory(bestMemory)
                            .build();
                })
                .collect(Collectors.toList()));

        // Sort entries based on sortBy (since native query doesn't support complex sorting)
        if ("acceptedCount".equals(sortField)) {
            entries.sort((a, b) -> Long.compare(b.getAcceptedCount(), a.getAcceptedCount()));
        } else if ("totalSubmissions".equals(sortField)) {
            entries.sort((a, b) -> Long.compare(b.getTotalSubmissions(), a.getTotalSubmissions()));
        } else if ("bestTime".equals(sortField)) {
            entries.sort((a, b) -> {
                if (a.getBestTime() == null && b.getBestTime() == null) return 0;
                if (a.getBestTime() == null) return 1;
                if (b.getBestTime() == null) return -1;
                return a.getBestTime().compareTo(b.getBestTime());
            });
        } else if ("bestMemory".equals(sortField)) {
            entries.sort((a, b) -> {
                if (a.getBestMemory() == null && b.getBestMemory() == null) return 0;
                if (a.getBestMemory() == null) return 1;
                if (b.getBestMemory() == null) return -1;
                return Long.compare(a.getBestMemory(), b.getBestMemory());
            });
        }

        // Calculate ranks (1-based)
        int startRank = page * size + 1;
        IntStream.range(0, entries.size())
                .forEach(i -> entries.get(i).setRank(startRank + i));

        log.info("Retrieved leaderboard with {} entries", entries.size());

        return LeaderboardResponse.builder()
                .entries(entries)
                .currentPage(page)
                .totalPages(leaderboardData.getTotalPages())
                .totalElements(leaderboardData.getTotalElements())
                .pageSize(size)
                .build();
    }
}

