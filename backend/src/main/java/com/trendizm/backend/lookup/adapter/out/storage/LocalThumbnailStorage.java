package com.trendizm.backend.lookup.adapter.out.storage;

import com.trendizm.backend.lookup.application.port.out.external.DownloadedImage;
import com.trendizm.backend.lookup.application.port.out.external.ThumbnailStorage;
import com.trendizm.backend.lookup.domain.enums.ThumbnailImageType;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 썸네일을 업로드 이미지 폴더(trendizm.upload.image.dir) 아래 thumbs 폴더에 저장한다. 따로 설정 키·환경 변수·볼륨을 두지 않는다(AGENTS.md "업로드 파일").
 * 이미지 폴더 기본값은 로컬 경로(backend/ 기준 ../frontend/public/images)이고, 운영은 TRENDIZM_UPLOAD_IMAGE_DIR(/data/images)로 바꾼다.
 * 시작할 때 이미지 폴더의 상위 폴더가 없으면 실패한다. 실행 위치가 다르거나 운영에서 환경 변수를 빠뜨렸을 때 첫 저장이 아니라 시작할 때 드러나게 한다.
 * 파일명은 서버가 만든 임의 이름(UUID 32자) + 확장자뿐이다. 읽을 때도 이 형식만 받아서 ../ 같은 경로로 다른 파일을 읽지 못하게 한다.
 */
@Component
public class LocalThumbnailStorage implements ThumbnailStorage {

    static final String SUBDIRECTORY = "thumbs";

    private static final Pattern FILENAME = Pattern.compile("^[0-9a-f]{32}\\.([a-z]+)$");

    private final Path directory;

    public LocalThumbnailStorage(@Value("${trendizm.upload.image.dir:../frontend/public/images}") String imageDirectory) {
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
    public String save(byte[] content, ThumbnailImageType type) {
        String filename = UUID.randomUUID().toString().replace("-", "") + "." + type.extension();
        try {
            Files.createDirectories(directory);
            Files.write(directory.resolve(filename), content, StandardOpenOption.CREATE_NEW);
        } catch (IOException e) {
            throw new UncheckedIOException("썸네일 저장 실패: " + filename, e);
        }
        return filename;
    }

    @Override
    public void delete(String filename) {
        if (filename == null || !FILENAME.matcher(filename).matches()) {
            return;
        }
        try {
            Files.deleteIfExists(directory.resolve(filename));
        } catch (IOException e) {
            throw new UncheckedIOException("썸네일 삭제 실패: " + filename, e);
        }
    }

    @Override
    public Optional<DownloadedImage> load(String filename) {
        if (filename == null) {
            return Optional.empty();
        }
        Matcher matcher = FILENAME.matcher(filename);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        Optional<ThumbnailImageType> type = ThumbnailImageType.fromExtension(matcher.group(1));
        Path file = directory.resolve(filename);
        if (type.isEmpty() || !Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            return Optional.of(new DownloadedImage(Files.readAllBytes(file), type.get()));
        } catch (IOException e) {
            throw new UncheckedIOException("썸네일 읽기 실패: " + filename, e);
        }
    }
}
