package app.sanctuary.api.content.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import app.sanctuary.api.content.dto.SaintDateGroupDto;
import app.sanctuary.api.content.dto.SaintDetailDto;
import app.sanctuary.api.content.dto.SaintSummaryDto;
import app.sanctuary.api.content.repository.SaintContentRepository;
import app.sanctuary.api.content.support.ContentNotFoundException;
import app.sanctuary.api.content.support.ContentRequestValidator;
import app.sanctuary.api.content.support.SupportedLanguage;

@Service
public class SaintContentService {

    private static final int MAX_DATE_RANGE_DAYS = 62;

    private final SaintContentRepository repository;
    private final ContentRequestValidator validator;

    private final DatedSaintCalendar calendar;

    public SaintContentService(SaintContentRepository repository, ContentRequestValidator validator, DatedSaintCalendar calendar) {
        this.calendar = calendar;
        this.repository = repository;
        this.validator = validator;
    }

    public List<SaintSummaryDto> list(String language, String query) {
        return repository.list(SupportedLanguage.from(language), query);
    }

    public List<SaintSummaryDto> getByFeastDay(int month, int day, String language) {
        validator.validateMonthDay(month, day);
        return repository.findByFeastDay(month, day, SupportedLanguage.from(language));
    }

    public List<SaintDateGroupDto> getByDateRange(LocalDate start, LocalDate end, String language) {
        validator.validateDateRange(start, end, MAX_DATE_RANGE_DAYS);
        SupportedLanguage supportedLanguage = SupportedLanguage.from(language);

        List<SaintDateGroupDto> response = new ArrayList<>();
        LocalDate cursor = start;
        while (!cursor.isAfter(end)) {
            response.add(new SaintDateGroupDto(
                cursor,
                calendar.entries(cursor, supportedLanguage, day -> repository.findByFeastDay(day.getMonthValue(), day.getDayOfMonth(), supportedLanguage),
                    day -> repository.findByFeastDay(day.getMonthValue(), day.getDayOfMonth(), SupportedLanguage.EN))
            ));
            cursor = cursor.plusDays(1);
        }
        return response;
    }

    public SaintDetailDto getBySlug(String slug, String language) {
        return repository.findBySlug(slug, SupportedLanguage.from(language))
            .orElseThrow(() -> new ContentNotFoundException("No saint found for slug: " + slug));
    }
}
