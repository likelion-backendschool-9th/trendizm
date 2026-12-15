package com.trendizm.backend.ranking.application.port.out.external;

/**
 * 순위 링크 썸네일 이미지 파일 저장소. 구현체는 adapter/out/storage/LocalRankingThumbnailStorage
 * (업로드 이미지 폴더 아래 thumbs, 주소 /images/thumbs/{파일명}).
 * 파일명은 서비스가 정한다(port/in/lib/RankingThumbnailFilename). 폴더 구분자(/, \)나 ..가 든 이름은 IllegalArgumentException.
 */
public interface RankingThumbnailStorage {

    /** 그 이름의 파일이 있으면 true */
    boolean exists(String filename);

    /** 저장한다. 같은 이름의 파일이 있으면 덮어쓴다 */
    void save(String filename, byte[] content);

    /** 이미 저장한 파일을 다른 이름으로 복사한다. 같은 게시물이 여러 순위에 걸려 있을 때 다시 받지 않으려고 쓴다 */
    void copy(String sourceFilename, String targetFilename);

    /** 지운다. 그 이름의 파일이 없으면 아무것도 하지 않는다 */
    void delete(String filename);
}
