package org.jober.jober.application;

import org.jober.jober.application.dto.CompanyCount;
import org.jober.jober.common.enums.ApplicationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ApplicationRepository extends JpaRepository<Application, Long> {

    boolean existsByJobOfferId(Long jobOfferId);

    boolean existsByStudentIdAndJobOfferId(Long studentId, Long jobOfferId);

    Page<Application> findByStudentId(Long studentId, Pageable pageable);

    @Query("""
            SELECT a FROM Application a
            JOIN a.jobOffer j
            JOIN j.company c
            WHERE c.id = :companyId
            """)
    Page<Application> findAllByCompanyId(@Param("companyId") Long companyId, Pageable pageable);

    @Query("""
            SELECT c.name AS company, COUNT(a) AS total
            FROM Application a
            JOIN a.jobOffer j
            JOIN j.company c
            WHERE a.student.id = :studentId
            GROUP BY c.name
            ORDER BY total DESC
            """)
    List<CompanyCount> countByCompany(@Param("studentId") Long studentId);

    List<Application> findByStatusAndUpdatedAtBefore(ApplicationStatus status, LocalDateTime cutoff);

    @Query("""
            SELECT a FROM Application a
            JOIN a.jobOffer j
            JOIN j.company c
            WHERE a.status = :status
              AND a.updatedAt < :cutoff
              AND c.id = :companyId
            """)
    List<Application> findStaleByCompanyId(@Param("status") ApplicationStatus status,
                                           @Param("cutoff") LocalDateTime cutoff,
                                           @Param("companyId") Long companyId);
}