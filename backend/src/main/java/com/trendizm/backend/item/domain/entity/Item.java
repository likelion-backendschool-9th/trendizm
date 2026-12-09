package com.trendizm.backend.item.domain.entity;

import com.trendizm.backend.global.entity.BaseTimeEntity;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import com.trendizm.backend.item.domain.enums.ItemStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * items 테이블. 질문 글에 등록한 추천 아이템.
 * 댓글과 따로 등록한다(댓글로 추천하면 내용이 바로 공개되므로). 잠금 해제는 아이템 하나 단위이고 가격은 unlockPrice다.
 * 등록자 본인에게는 처음부터 열린 상태로 보여 준다.
 * 관리자가 숨기면 status가 HIDDEN이 되고, 등록자와 이미 열람한 회원에게도 보이지 않는다.
 * 바뀐 칼럼만 저장해서(@DynamicUpdate), 숨김과 광고 표시가 겹쳐도 서로 되돌리지 않는다.
 */
@Entity
@Table(name = Item.TABLE_NAME, indexes = {
        @Index(columnList = "question_id"),
        // 회원별 추천 아이템 수(관리자 회원 관리)
        @Index(columnList = "user_id")
})
@DynamicUpdate
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Item extends BaseTimeEntity {

    /** 테이블 이름. 신고(accuses.target)에 추천 아이템 대상으로 저장한다 */
    public static final String TABLE_NAME = "items";

    /** 열람 가격 기본값 (ERD items.unlock_price default 100) */
    public static final int DEFAULT_UNLOCK_PRICE = 100;

    /** 등록자 연령대·성별 칼럼 길이 */
    public static final int TARGET_LENGTH = 10;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long questionId;

    /** 추천 아이템 등록자 (열람될 때마다 포인트 적립) */
    @Column(nullable = false)
    private Long userId;

    /** 아이템 이름 */
    @Column(nullable = false, length = 100)
    private String title;

    /** 판매처 */
    @Column(length = 100)
    private String seller;

    /** 가격 (원) */
    private Integer price;

    /** 예: ["화이트", "폭신한 재질"] (ERD jsonb) */
    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> tags;

    @Column(nullable = false, columnDefinition = "text")
    private String description;

    @Column(length = 500)
    private String imageUrl;

    /** 판매처 상품 페이지 */
    @Column(length = 500)
    private String linkUrl;

    /** 등록할 때 등록자 사용자화 정보에서 복사한 연령대 (예: 20대 초반). 답하지 않았으면 null. 나중에 회원이 바꿔도 그대로다 */
    @Column(length = TARGET_LENGTH)
    private String targetAgeGroup;

    /** 등록할 때 등록자 사용자화 정보에서 복사한 성별. 답하지 않았으면 null */
    @Column(length = TARGET_LENGTH)
    private String targetGender;

    @Column(nullable = false)
    private int unlockPrice;

    /**
     * 추천한 사람이 등록할 때 고른 광고 표시(여러 개, enum 선언 순서). 예: ["FREE_PRODUCT", "AFFILIATE"] (ERD jsonb).
     * 이 칸이 생기기 전에 등록한 아이템은 null이고, 해당 없음(NONE)으로 본다.
     * 관리자가 광고로 표시하면 고른 값은 두고 ADMIN_MARKED를 덧붙인다
     */
    @JdbcTypeCode(SqlTypes.JSON)
    private List<ItemAdDisclosure> adDisclosures;

    /** 노출 상태. 기본값(DEFAULT 'PUBLIC')은 이미 아이템이 있는 DB에 칼럼을 추가할 때 기존 행을 채우려고 둔다 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @ColumnDefault("'PUBLIC'")
    private ItemStatus status;

    private Item(Long questionId, Long userId, String title, String seller, Integer price, List<String> tags,
                 String description, String imageUrl, String linkUrl,
                 List<ItemAdDisclosure> adDisclosures, String targetAgeGroup, String targetGender) {
        this.questionId = Objects.requireNonNull(questionId, "questionId");
        this.userId = Objects.requireNonNull(userId, "userId");
        this.title = Objects.requireNonNull(title, "title");
        this.seller = seller;
        this.price = price;
        this.tags = tags == null ? List.of() : List.copyOf(tags);
        this.description = Objects.requireNonNull(description, "description");
        this.imageUrl = imageUrl;
        this.linkUrl = linkUrl;
        this.targetAgeGroup = fitTarget(targetAgeGroup);
        this.targetGender = fitTarget(targetGender);
        if (!ItemAdDisclosure.isValidSelection(adDisclosures)) {
            throw new IllegalArgumentException("함께 고를 수 없는 광고 표시입니다. adDisclosures=" + adDisclosures);
        }
        this.adDisclosures = adDisclosures.stream().distinct().sorted().toList();
        this.unlockPrice = DEFAULT_UNLOCK_PRICE;
        this.status = ItemStatus.PUBLIC;
    }

    /** 광고 표시가 비었거나 함께 고를 수 없는 조합이면 IllegalArgumentException (ItemAdDisclosure.isValidSelection) */
    public static Item create(Long questionId, Long userId, String title, String seller, Integer price,
                              List<String> tags, String description, String imageUrl, String linkUrl,
                              List<ItemAdDisclosure> adDisclosures, String targetAgeGroup, String targetGender) {
        return new Item(questionId, userId, title, seller, price, tags, description, imageUrl, linkUrl, adDisclosures,
                targetAgeGroup, targetGender);
    }

    /**
     * 칼럼 길이를 넘는 값은 저장하지 않는다(null). 선택지 이름은 질문 SQL에서 10자 이하로 정하지만,
     * 문구가 바뀌어 길어져도 추천 아이템 등록이 실패하지 않게 한다
     */
    private static String fitTarget(String value) {
        return value == null || value.length() > TARGET_LENGTH ? null : value;
    }

    /** 이 칸이 생기기 전에 등록한 아이템은 해당 없음으로 본다 */
    public List<ItemAdDisclosure> getAdDisclosures() {
        return adDisclosures == null ? List.of(ItemAdDisclosure.NONE) : List.copyOf(adDisclosures);
    }

    /** 복사해 둔 등록자 연령대·성별을 비운다(탈퇴 회원 익명화) */
    public void clearTargetProfile() {
        this.targetAgeGroup = null;
        this.targetGender = null;
    }

    /** 관리자가 광고로 표시했는지 */
    public boolean isAdminAd() {
        return getAdDisclosures().contains(ItemAdDisclosure.ADMIN_MARKED);
    }

    /** 관리자가 광고로 표시한다. 이미 표시했으면 그대로 둔다 */
    public void markAdminAd() {
        if (!isAdminAd()) {
            this.adDisclosures = Stream.concat(getAdDisclosures().stream(), Stream.of(ItemAdDisclosure.ADMIN_MARKED))
                    .toList();
        }
    }

    /** 관리자 광고 표시를 푼다. 추천한 사람이 고른 값만 남는다 */
    public void unmarkAdminAd() {
        if (isAdminAd()) {
            this.adDisclosures = getAdDisclosures().stream()
                    .filter(ItemAdDisclosure::isSelectable)
                    .toList();
        }
    }

    public boolean isPublic() {
        return status == ItemStatus.PUBLIC;
    }

    /** 관리자 숨김·숨김 해제 */
    public void changeStatus(ItemStatus status) {
        this.status = Objects.requireNonNull(status, "status");
    }

    public boolean isOwnedBy(Long memberId) {
        return memberId != null && memberId.equals(userId);
    }
}
