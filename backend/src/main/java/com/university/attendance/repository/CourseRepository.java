package com.university.attendance.repository;

import com.university.attendance.domain.Course;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseRepository extends JpaRepository<Course, Long> {
    boolean existsByCourseCodeIgnoreCase(String courseCode);

    List<Course> findByLecturerId(Long lecturerId);
}
