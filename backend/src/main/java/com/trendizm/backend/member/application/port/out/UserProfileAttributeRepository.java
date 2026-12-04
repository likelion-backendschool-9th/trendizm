package com.trendizm.backend.member.application.port.out;

import com.trendizm.backend.member.domain.entity.UserProfileAttribute;
import java.util.List;

/** 구현체는 adapter/out/persistence/JpaUserProfileAttributeRepository */
public interface UserProfileAttributeRepository {

    UserProfileAttribute save(UserProfileAttribute attribute);

    List<UserProfileAttribute> findAll();
}
