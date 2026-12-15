package com.trendizm.backend.mypage.application.port.in;

import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.lookup.application.port.MemeCommentService;
import com.trendizm.backend.mypage.application.dto.MypageResponse;
import com.trendizm.backend.mypage.application.port.MypageService;
import com.trendizm.backend.point.application.port.PointService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MypageServiceImpl implements MypageService {

    private final PointService pointService;
    private final MemeCommentService memeCommentService;
    private final ItemService itemService;

    /**
     * 댓글 수는 사용자 화면용 조회(밈 댓글 + 아이템 댓글)로 센다. 관리자 활동 수와 세는 기준이 따로 바뀔 수 있어 나눴다(쿼리 3번).
     * 지갑이 없는 회원(포인트를 받은 적 없음)은 잔액 0이다(getBalance가 그렇게 준다)
     */
    @Override
    public MypageResponse getSummary(Long userId) {
        long comments = memeCommentService.countComments(userId) + itemService.countComments(userId);
        return new MypageResponse(pointService.getBalance(userId).balance(), comments);
    }
}
