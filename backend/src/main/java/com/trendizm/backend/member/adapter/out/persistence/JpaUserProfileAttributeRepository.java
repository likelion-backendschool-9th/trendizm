package com.trendizm.backend.member.adapter.out.persistence;

import com.trendizm.backend.member.application.port.out.UserProfileAttributeRepository;
import com.trendizm.backend.member.domain.entity.UserProfileAttribute;
import org.springframework.data.jpa.repository.JpaRepository;

/** UserProfileAttributeRepository(out 포트)의 메서드를 Spring Data가 구현한다 */
public interface JpaUserProfileAttributeRepository
        extends JpaRepository<UserProfileAttribute, Long>, UserProfileAttributeRepository {
}
