package com.glr.codingplatform.controller;

import com.glr.codingplatform.dto.ApiResponse;
import com.glr.codingplatform.dto.LeaderboardResponse;
import com.glr.codingplatform.service.LeaderboardService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/v1/leaderboard")
@RequiredArgsConstructor
public class LeaderboardController {

    private final LeaderboardService leaderboardService;

    @GetMapping
    public ResponseEntity<ApiResponse<LeaderboardResponse>> getLeaderboard(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "acceptedCount") String sortBy,
            @RequestParam(required = false) java.util.UUID problemId) {

        log.debug("GET /api/v1/leaderboard - page: {}, size: {}, sortBy: {}, problemId: {}", 
                page, size, sortBy, problemId);

        LeaderboardResponse response = leaderboardService.getLeaderboard(page, size, sortBy, problemId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}

