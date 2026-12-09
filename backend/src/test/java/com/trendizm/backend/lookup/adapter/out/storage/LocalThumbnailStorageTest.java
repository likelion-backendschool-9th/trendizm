package com.trendizm.backend.lookup.adapter.out.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.lookup.domain.enums.ThumbnailImageType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalThumbnailStorageTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    @TempDir
    Path dir;

    @Test
    @DisplayName("저장하면 이미지 폴더 아래 thumbs에 임의 파일명(32자 + 확장자)으로 두고, 그 이름으로 같은 내용과 형식을 읽는다")
    void 저장과_읽기() {
        Path images = dir.resolve("images");
        LocalThumbnailStorage storage = new LocalThumbnailStorage(images.toString());

        String filename = storage.save(PNG, ThumbnailImageType.PNG);

        assertThat(filename).matches("^[0-9a-f]{32}\\.png$");
        assertThat(images.resolve(LocalThumbnailStorage.SUBDIRECTORY).resolve(filename)).exists();
        assertThat(storage.load(filename)).hasValueSatisfying(image -> {
            assertThat(image.content()).isEqualTo(PNG);
            assertThat(image.type()).isEqualTo(ThumbnailImageType.PNG);
        });
        assertThat(storage.save(PNG, ThumbnailImageType.PNG)).isNotEqualTo(filename);
    }

    @Test
    @DisplayName("이미지 폴더가 아직 없어도 상위 폴더가 있으면 시작할 때 thumbs 폴더까지 만든다")
    void 시작할_때_폴더_생성() {
        Path images = dir.resolve("images");

        new LocalThumbnailStorage(images.toString());

        assertThat(images.resolve(LocalThumbnailStorage.SUBDIRECTORY)).isDirectory();
    }

    @Test
    @DisplayName("이미지 폴더의 상위 폴더가 없으면(실행 위치가 다르거나 운영 환경 변수를 빠뜨린 경우) 시작할 때 실패한다")
    void 상위_폴더가_없으면_실패() {
        Path images = dir.resolve("missing").resolve("images");

        assertThatThrownBy(() -> new LocalThumbnailStorage(images.toString()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(dir.resolve("missing").toString());
        assertThat(dir.resolve("missing")).doesNotExist();
    }

    @Test
    @DisplayName("서버가 만든 형식이 아닌 파일명(경로 이동·다른 확장자)이나 없는 파일은 읽지 않는다")
    void 잘못된_파일명() throws Exception {
        Path images = dir.resolve("images");
        LocalThumbnailStorage storage = new LocalThumbnailStorage(images.toString());
        Path thumbs = images.resolve(LocalThumbnailStorage.SUBDIRECTORY);
        Files.writeString(images.resolve("secret.txt"), "secret");
        Files.write(thumbs.resolve("0123456789abcdef0123456789abcdef.svg"), PNG);

        for (String filename : List.of("../secret.txt", "..%2Fsecret.txt", "secret.txt", "a.jpg",
                "0123456789abcdef0123456789abcdef.svg", "0123456789abcdef0123456789abcdef.jpg", "")) {
            assertThat(storage.load(filename)).as(filename).isEmpty();
        }
        assertThat(storage.load(null)).isEmpty();
    }
}
