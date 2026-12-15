package com.trendizm.backend.ranking.adapter.out.storage;

import com.trendizm.backend.ranking.application.port.out.external.RankingThumbnailStorage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 순위 링크 썸네일을 업로드 이미지 폴더(trendizm.upload.image.dir) 아래 thumbs 폴더에 저장한다. 주소는 /images/thumbs/{파일명}.
 * 밈 문서 썸네일(lookup LocalThumbnailStorage)과 같은 폴더다. 따로 설정 키·환경 변수·볼륨을 두지 않는다(AGENTS.md "업로드 파일").
 * 밈 문서 썸네일은 UUID 32자 이름이고 순위 썸네일은 날짜로 시작하는 이름(RankingThumbnailFilename)이라 겹치지 않는다.
 * 시작할 때 이미지 폴더의 상위 폴더가 없으면 실패한다. 실행 위치가 다르거나 운영에서 환경 변수를 빠뜨렸을 때 첫 저장이 아니라 시작할 때 드러나게 한다.
 * 파일명은 폴더 구분자나 ..를 받지 않고, 풀어 낸 경로가 thumbs 폴더 안인지 한 번 더 확인한다.
 */
@Component
public class LocalRankingThumbnailStorage implements RankingThumbnailStorage {

    /** lookup LocalThumbnailStorage와 같은 하위 폴더. 응답 주소(RankingLinkResponse.THUMBNAIL_PATH)와 맞춘다 */
    static final String SUBDIRECTORY = "thumbs";

    private final Path directory;

    public LocalRankingThumbnailStorage(@Value("${trendizm.upload.image.dir:../frontend/public/images}") String imageDirectory) {
        Path images = Path.of(imageDirectory).toAbsolutePath().normalize();
        Path parent = images.getParent();
        if (parent == null || !Files.isDirectory(parent)) {
            throw new IllegalStateException("업로드 이미지 폴더의 상위 폴더가 없습니다: " + parent
                    + " (backend/에서 실행하거나 trendizm.upload.image.dir에 절대 경로를 적어 주세요)");
        }
        this.directory = images.resolve(SUBDIRECTORY);
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            throw new UncheckedIOException("썸네일 폴더를 만들지 못했습니다: " + directory, e);
        }
    }

    @Override
    public boolean exists(String filename) {
        return Files.isRegularFile(resolve(filename));
    }

    @Override
    public void save(String filename, byte[] content) {
        Path file = resolve(filename);
        try {
            Files.createDirectories(directory);
            Files.write(file, content, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE);
        } catch (IOException e) {
            throw new UncheckedIOException("순위 썸네일 저장 실패: " + filename, e);
        }
    }

    @Override
    public void copy(String sourceFilename, String targetFilename) {
        Path source = resolve(sourceFilename);
        Path target = resolve(targetFilename);
        if (source.equals(target)) {
            return;
        }
        try {
            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("순위 썸네일 복사 실패: " + sourceFilename + " → " + targetFilename, e);
        }
    }

    @Override
    public void delete(String filename) {
        try {
            Files.deleteIfExists(resolve(filename));
        } catch (IOException e) {
            throw new UncheckedIOException("순위 썸네일 삭제 실패: " + filename, e);
        }
    }

    /** thumbs 폴더 안의 파일 경로. 폴더 구분자·..·빈 이름이거나 폴더 밖을 가리키면 IllegalArgumentException */
    Path resolve(String filename) {
        if (filename == null || filename.isBlank() || filename.contains("/") || filename.contains("\\")
                || filename.contains("..") || filename.startsWith(".")) {
            throw new IllegalArgumentException("쓸 수 없는 썸네일 파일명: " + filename);
        }
        Path file = directory.resolve(filename).normalize();
        if (!directory.equals(file.getParent())) {
            throw new IllegalArgumentException("쓸 수 없는 썸네일 파일명: " + filename);
        }
        return file;
    }
}
