package com.lifora.api.common;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

import java.util.List;
import java.util.Optional;

@NoRepositoryBean
public interface OwnedRepository<T extends OwnedEntity> extends JpaRepository<T, Long> {
    List<T> findByUserIdOrderByIdDesc(Long userId);
    Optional<T> findByIdAndUserId(Long id, Long userId);
    long countByUserId(Long userId);
    void deleteByIdAndUserId(Long id, Long userId);
    List<T> findByUserId(Long userId);
}
