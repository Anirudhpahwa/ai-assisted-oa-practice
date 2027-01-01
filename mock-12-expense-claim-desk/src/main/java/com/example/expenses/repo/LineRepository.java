package com.example.expenses.repo;

import com.example.expenses.model.ClaimLine;
import com.example.expenses.model.ClaimStatus;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LineRepository extends JpaRepository<ClaimLine, Long> {

    List<ClaimLine> findByClaimIdOrderByIdAsc(Long claimId);

    long countByClaimId(Long claimId);

    @Query("select count(l) > 0 from ClaimLine l, Claim c where l.claimId = c.id "
            + "and c.claimant = :claimant and l.receiptNo = :receiptNo and c.status <> :excluded")
    boolean receiptUsed(@Param("claimant") String claimant, @Param("receiptNo") String receiptNo,
                        @Param("excluded") ClaimStatus excluded);

    @Query("select l from ClaimLine l, Claim c where l.claimId = c.id and c.status in :statuses "
            + "and l.spentOn >= :from and l.spentOn < :to order by l.id")
    List<ClaimLine> findForReport(@Param("statuses") Collection<ClaimStatus> statuses,
                                  @Param("from") LocalDate from, @Param("to") LocalDate to);
}
