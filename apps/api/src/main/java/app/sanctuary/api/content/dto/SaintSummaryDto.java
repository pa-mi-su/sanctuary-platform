package app.sanctuary.api.content.dto;

import java.util.List;
import com.fasterxml.jackson.annotation.JsonInclude;

public record SaintSummaryDto(
    String id,
    String slug,
    String name,
    int feastMonth,
    int feastDay,
    String feastLabel,
    String summary,
    String imageUrl,
    List<String> patronages,
    List<String> intentions,
    @JsonInclude(JsonInclude.Include.NON_NULL) String observanceNote
) {
    public SaintSummaryDto(String id, String slug, String name, int feastMonth, int feastDay,
                           String feastLabel, String summary, String imageUrl,
                           List<String> patronages, List<String> intentions) {
        this(id, slug, name, feastMonth, feastDay, feastLabel, summary, imageUrl, patronages, intentions, null);
    }
}
