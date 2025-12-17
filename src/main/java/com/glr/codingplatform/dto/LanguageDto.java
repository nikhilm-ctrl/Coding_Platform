package com.glr.codingplatform.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LanguageDto {
    
    private Integer id;
    private String name;
    
    @JsonProperty("is_archived")
    private Boolean isArchived;
}

