package com.capstone.adproject.repositories;

import org.springframework.data.jpa.repository.JpaRepository;

import com.capstone.adproject.model.DailyReportSettings;

public interface DailyReportSettingsRepository extends JpaRepository<DailyReportSettings, Long> {
}
