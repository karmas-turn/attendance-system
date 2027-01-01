package com.university.attendance.repository;

import com.university.attendance.domain.LectureHall;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LectureHallRepository extends JpaRepository<LectureHall, Long> {
    boolean existsByBuildingNameIgnoreCaseAndHallNameIgnoreCase(String buildingName, String hallName);
}
