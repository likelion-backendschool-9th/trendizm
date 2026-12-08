package com.trendizm.backend.feed.application.port.out.external;

import java.util.List;

/**
 * 피드 썸네일 이미지 파일 저장소. 구현체는 adapter/out/storage/LocalFeedThumbnailStorage
 * (업로드 이미지 폴더 아래 feeds, 주소 /images/feeds/{파일명}). 피드 썸네일만 두는 폴더다.
 * 파일명은 서비스가 정한다(port/in/lib/FeedThumbnailFilename). 폴더 구분자(/, \)나 ..가 든 이름은 IllegalArgumentException.
 */
public interface FeedThumbnailStorage {

    /** 저장한다. 같은 이름의 파일이 있으면 덮어쓴다 */
    void save(String filename, byte[] content);

    /** 폴더에 있는 파일 이름. 이름 순이다. 하위 폴더, 링크, .으로 시작하는 파일은 빼고, 폴더가 없으면 빈 목록이다 */
    List<String> listFilenames();

    /** 지운다. 지웠으면 true, 파일이 없으면 false. 지우지 못하면 UncheckedIOException */
    boolean delete(String filename);
}
