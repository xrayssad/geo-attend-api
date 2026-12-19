package com.geoattend.service;

import com.geoattend.dto.request.HolidayRequest;
import com.geoattend.dto.response.HolidayResponse;
import com.geoattend.exception.ApiException;
import com.geoattend.model.Holiday;
import com.geoattend.repository.HolidayRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class HolidayService {

    private final HolidayRepository holidayRepository;

    @Transactional(readOnly = true)
    public List<HolidayResponse> all() {
        return holidayRepository.findAllByOrderByDateDesc().stream().map(HolidayResponse::from).toList();
    }

    @Transactional
    public HolidayResponse create(HolidayRequest req) {
        if (holidayRepository.existsByDate(req.date())) {
            throw ApiException.conflict("There is already a holiday on " + req.date());
        }
        return HolidayResponse.from(holidayRepository.save(
                Holiday.builder().date(req.date()).name(req.name().trim()).build()));
    }

    @Transactional
    public void delete(String id) {
        if (!holidayRepository.existsById(id)) {
            throw ApiException.notFound("Holiday");
        }
        holidayRepository.deleteById(id);
    }
}
