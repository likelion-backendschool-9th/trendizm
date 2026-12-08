package com.trendizm.backend.feed.adapter.out.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("피드 썸네일 파일 저장소")
class LocalFeedThumbnailStorageTest {

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1};

    @TempDir
    Path root;

    @Test
    @DisplayName("업로드 이미지 폴더 아래 feeds에 저장하고, 파일 이름을 이름 순으로 준다. 하위 폴더와 .으로 시작하는 파일은 뺀다")
    void 저장과_목록() throws IOException {
        LocalFeedThumbnailStorage storage = new LocalFeedThumbnailStorage(root.resolve("images").toString());
        storage.save("b.jpg", JPEG);
        storage.save("a.png", JPEG);
        Path feeds = root.resolve("images/feeds");
        Files.createDirectories(feeds.resolve("sub"));
        Files.write(feeds.resolve(".keep"), new byte[0]);

        assertThat(feeds.resolve("b.jpg")).hasBinaryContent(JPEG);
        assertThat(storage.listFilenames()).containsExactly("a.png", "b.jpg");
    }

    @Test
    @DisplayName("지우면 true, 없는 파일이면 false. 폴더 밖을 가리키는 이름은 IllegalArgumentException이고 지우지 않는다")
    void 지우기() throws IOException {
        LocalFeedThumbnailStorage storage = new LocalFeedThumbnailStorage(root.resolve("images").toString());
        storage.save("a.jpg", JPEG);
        Path outside = Files.write(root.resolve("images/outside.jpg"), JPEG);

        assertThat(storage.delete("a.jpg")).isTrue();
        assertThat(storage.delete("a.jpg")).isFalse();
        for (String name : new String[] {"../outside.jpg", "sub/a.jpg", "..", ".keep", " "}) {
            assertThatThrownBy(() -> storage.delete(name)).as(name).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(outside).exists();
    }

    @Test
    @DisplayName("폴더가 없어졌으면 목록은 비어 있다")
    void 폴더_없음() throws IOException {
        LocalFeedThumbnailStorage storage = new LocalFeedThumbnailStorage(root.resolve("images").toString());
        Files.delete(root.resolve("images/feeds"));

        assertThat(storage.listFilenames()).isEmpty();
    }
}
