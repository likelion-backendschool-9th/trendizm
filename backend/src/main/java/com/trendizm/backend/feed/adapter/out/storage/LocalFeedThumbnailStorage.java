package com.trendizm.backend.feed.adapter.out.storage;

import com.trendizm.backend.feed.application.port.out.external.FeedThumbnailStorage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 피드 썸네일을 업로드 이미지 폴더(trendizm.upload.image.dir) 아래 feeds 폴더에 저장한다. 주소는 /images/feeds/{파일명}.
 * 피드 썸네일만 두는 폴더라, feeds.thumbnail에 없는 파일을 찾아 지울 수 있다(FeedCollectService.cleanupThumbnails).
 * 따로 설정 키·환경 변수·볼륨을 두지 않는다(AGENTS.md "업로드 파일").
 * 시작할 때 이미지 폴더의 상위 폴더가 없으면 실패한다. 실행 위치가 다르거나 운영에서 환경 변수를 빠뜨렸을 때 첫 저장이 아니라 시작할 때 드러나게 한다.
 * 파일명은 폴더 구분자나 ..를 받지 않고, 풀어 낸 경로가 feeds 폴더 안인지 한 번 더 확인한다.
 */
@Component
public class LocalFeedThumbnailStorage implements FeedThumbnailStorage {

    /** 피드 썸네일만 두는 하위 폴더. 응답 주소(FeedResponse.THUMBNAIL_PATH)와 맞춘다 */
    static final String SUBDIRECTORY = "feeds";

    private final Path directory;

    public LocalFeedThumbnailStorage(@Value("${trendizm.upload.image.dir:../frontend/public/images}") String imageDirectory) {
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
    public void save(String filename, byte[] content) {
        Path file = resolve(filename);
        try {
            Files.createDirectories(directory);
            Files.write(file, content, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE);
        } catch (IOException e) {
            throw new UncheckedIOException("피드 썸네일 저장 실패: " + filename, e);
        }
    }

    @Override
    public List<String> listFilenames() {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(directory)) {
            return files
                    .filter(file -> Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
                    .map(file -> file.getFileName().toString())
                    .filter(name -> !name.startsWith("."))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("피드 썸네일 폴더를 읽지 못했습니다: " + directory, e);
        }
    }

    @Override
    public boolean delete(String filename) {
        Path file = resolve(filename);
        try {
            return Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new UncheckedIOException("피드 썸네일 삭제 실패: " + filename, e);
        }
    }

    /** feeds 폴더 안의 파일 경로. 폴더 구분자·..·빈 이름이거나 폴더 밖을 가리키면 IllegalArgumentException */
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
