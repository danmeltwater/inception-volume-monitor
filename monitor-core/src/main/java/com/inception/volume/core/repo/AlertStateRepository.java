package com.inception.volume.core.repo;

import com.inception.volume.core.domain.AlertState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AlertStateRepository extends JpaRepository<AlertState, String> {
    Optional<AlertState> findByAlertKey(String alertKey);
}
