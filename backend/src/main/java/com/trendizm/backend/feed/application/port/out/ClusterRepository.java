package com.trendizm.backend.feed.application.port.out;

import com.trendizm.backend.feed.domain.entity.Cluster;
import com.trendizm.backend.feed.domain.enums.FeedStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** 구현체는 adapter/out/persistence/JpaClusterRepository (Spring Data가 자동 구현) */
public interface ClusterRepository {

    Cluster save(Cluster cluster);

    /** 이름이 글자 그대로 같은 클러스터 */
    Optional<Cluster> findByName(String name);

    /** 클러스터 전부. 최근에 만든 것부터(id 내림차순) */
    List<Cluster> findAllByOrderByIdDesc();

    /** id가 ids 중 하나인 클러스터. 없는 id는 빠진다 */
    List<Cluster> findByIdIn(Collection<Long> ids);

    /** 이름이 names 중 하나와 글자 그대로 같은 클러스터. 없는 이름은 빠진다 */
    List<Cluster> findByNameIn(Collection<String> names);

    /** 공개 클러스터가 하나라도 있으면 true */
    boolean existsByIsPublicTrue();

    /** 이름에 name이 들어간 클러스터(대소문자 무시, %·_는 글자 그대로). 최근에 만든 것부터 */
    Page<Cluster> findByNameContainingIgnoreCaseOrderByIdDesc(String name, Pageable pageable);

    /** 공개 여부가 isPublic이고 이름에 name이 들어간 클러스터. 최근에 만든 것부터 */
    Page<Cluster> findByIsPublicAndNameContainingIgnoreCaseOrderByIdDesc(boolean isPublic, String name,
                                                                        Pageable pageable);

    /** 목록(findByNameContainingIgnoreCaseOrderByIdDesc)과 같은 조건의 개수. 전체 공개·비공개 전에 화면에서 본 수와 비교한다 */
    long countByNameContainingIgnoreCase(String name);

    /** 목록(findByIsPublicAndNameContainingIgnoreCaseOrderByIdDesc)과 같은 조건의 개수 */
    long countByIsPublicAndNameContainingIgnoreCase(boolean isPublic, String name);

    /**
     * 이름 패턴에 맞고 지금 공개 여부가 current인 클러스터만 target으로 바꾼다. 바뀐 행 수를 돌려준다.
     * pattern은 목록 조회(ContainingIgnoreCase)와 같다. %로 감싸고, %·_·\는 이스케이프한 값이다. 대소문자는 쿼리에서 무시한다.
     */
    int updatePublicByNamePattern(boolean target, boolean current, String pattern);

    /**
     * 공개 클러스터 중 이은 피드(상태가 status인 것)가 많은 것부터, 같으면 최근에 만든 것부터 pageable 크기만큼.
     * 그런 피드가 하나도 없는 클러스터는 빠진다. 구현은 JpaClusterRepository의 @Query
     */
    List<Cluster> findPublicOrderByFeedCount(FeedStatus status, Pageable pageable);
}
