package com.trendizm.backend.ranking.adapter.out.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalRankingThumbnailStorageTest {

    @TempDir
    private Path root;

    @Test
    @DisplayName("업로드 이미지 폴더 아래 thumbs에 저장하고, 같은 이름이면 덮어쓴다")
    void 저장() throws Exception {
        LocalRankingThumbnailStorage storage = new LocalRankingThumbnailStorage(root.resolve("images").toString());

        storage.save("20261201-110000-instagram-food-두쫀쿠-01.jpg", new byte[] {1, 2});
        storage.save("20261201-110000-instagram-food-두쫀쿠-01.jpg", new byte[] {3});

        Path file = root.resolve("images/thumbs/20261201-110000-instagram-food-두쫀쿠-01.jpg");
        assertThat(Files.readAllBytes(file)).containsExactly(3);
        assertThat(storage.exists("20261201-110000-instagram-food-두쫀쿠-01.jpg")).isTrue();
        assertThat(storage.exists("20261201-110000-instagram-food-없음-01.jpg")).isFalse();
    }

    @Test
    @DisplayName("같은 게시물의 다른 링크는 저장한 파일을 다른 이름으로 복사한다")
    void 복사() throws Exception {
        LocalRankingThumbnailStorage storage = new LocalRankingThumbnailStorage(root.resolve("images").toString());
        storage.save("a-1.jpg", new byte[] {7});

        storage.copy("a-1.jpg", "b-2.jpg");

        assertThat(Files.readAllBytes(root.resolve("images/thumbs/b-2.jpg"))).containsExactly(7);
    }

    @Test
    @DisplayName("지우면 그 파일만 없어지고, 없는 파일을 지워도 실패하지 않는다. 잘못된 이름은 받지 않는다")
    void 삭제() throws Exception {
        LocalRankingThumbnailStorage storage = new LocalRankingThumbnailStorage(root.resolve("images").toString());
        storage.save("a-1.jpg", new byte[] {7});
        storage.save("b-2.jpg", new byte[] {8});

        storage.delete("a-1.jpg");
        storage.delete("a-1.jpg");

        assertThat(storage.exists("a-1.jpg")).isFalse();
        assertThat(storage.exists("b-2.jpg")).isTrue();
        assertThatThrownBy(() -> storage.delete("../b-2.jpg")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("폴더 구분자·..·.으로 시작하는 이름은 받지 않는다(thumbs 밖에 쓰지 못하게)")
    void 잘못된_파일명() {
        LocalRankingThumbnailStorage storage = new LocalRankingThumbnailStorage(root.resolve("images").toString());

        for (String filename : List.of("../a.jpg", "a/b.jpg", "a\\b.jpg", "..", ".hidden", "", " ")) {
            assertThatThrownBy(() -> storage.save(filename, new byte[] {1})).as(filename)
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(root.resolve("a.jpg")).doesNotExist();
    }

    @Test
    @DisplayName("업로드 이미지 폴더의 상위 폴더가 없으면 시작할 때 실패한다")
    void 상위_폴더_없음() {
        assertThatThrownBy(() -> new LocalRankingThumbnailStorage(root.resolve("missing/images").toString()))
                .isInstanceOf(IllegalStateException.class);
    }
}
