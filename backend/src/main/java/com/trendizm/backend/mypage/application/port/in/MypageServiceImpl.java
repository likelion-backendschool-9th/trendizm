package com.trendizm.backend.mypage.application.port.in;

import com.trendizm.backend.item.application.dto.ItemActivityCounts;
import com.trendizm.backend.item.application.port.ItemModerationService;
import com.trendizm.backend.lookup.application.dto.MemeActivityCounts;
import com.trendizm.backend.lookup.application.port.MemeAdminService;
import com.trendizm.backend.mypage.application.dto.MypageSummary;
import com.trendizm.backend.mypage.application.port.MypageService;
import com.trendizm.backend.point.application.port.PointService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MypageServiceImpl implements MypageService {

    private final PointService pointService;
    private final MemeAdminService memeAdminService;
    private final ItemModerationService itemModerationService;

    /**
     * 댓글 수는 관리자 회원 목록과 같은 활동 수 조회를 회원 한 명으로 부른다(받은 id는 활동이 없어도 결과에 있다).
     * 지갑이 없는 회원(포인트를 받은 적 없음)은 잔액 0이다(getBalance가 그렇게 준다)
     */
    @Override
    public MypageSummary getSummary(Long userId) {
        List<Long> ids = List.of(userId);
        MemeActivityCounts memes = memeAdminService.getActivityCounts(ids).get(userId);
        ItemActivityCounts items = itemModerationService.getActivityCounts(ids).get(userId);
        long comments = (memes == null ? 0 : memes.comments()) + (items == null ? 0 : items.comments());
        return new MypageSummary(pointService.getBalance(userId).balance(), comments);
    }
}
