package com.trendizm.backend.item.application.port.in;

import com.trendizm.backend.accuse.application.dto.AccuseResponse;
import com.trendizm.backend.accuse.application.dto.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.item.application.dto.CreateItemAccuseCommand;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.application.port.ItemAccuseService;
import com.trendizm.backend.item.application.port.out.ItemCommentRepository;
import com.trendizm.backend.item.application.port.out.ItemQuestionRepository;
import com.trendizm.backend.item.application.port.out.ItemRepository;
import com.trendizm.backend.item.application.port.out.ItemUnlockRepository;
import com.trendizm.backend.item.domain.entity.Item;
import com.trendizm.backend.item.domain.entity.ItemComment;
import com.trendizm.backend.item.domain.entity.ItemQuestion;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ItemAccuseServiceImpl implements ItemAccuseService {

    private final ItemQuestionRepository questionRepository;
    private final ItemRepository itemRepository;
    private final ItemCommentRepository commentRepository;
    private final ItemUnlockRepository unlockRepository;
    /** 호출 방향은 item → accuse만이다. accuse는 item을 부르지 않는다 */
    private final AccuseService accuseService;

    @Override
    @Transactional
    public AccuseResponse accuseQuestion(CreateItemAccuseCommand command) {
        ItemQuestion question = questionRepository.findById(command.targetId())
                .filter(ItemQuestion::isPublic)
                .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_QUESTION_NOT_FOUND));
        return accuse(ItemQuestion.TABLE_NAME, question.getId(), question.getUserId(), null, command);
    }

    /**
     * 등록자는 열람 기록이 없어도 내용을 알기 때문에 열람 검사를 건너뛰고, 자기 글 신고는 accuse가 ACCUSE_OWN_TARGET으로 막는다
     */
    @Override
    @Transactional
    public AccuseResponse accuseRecommendation(CreateItemAccuseCommand command) {
        Item item = itemRepository.findById(command.targetId())
                .filter(Item::isPublic)
                .filter(found -> isPublicQuestion(found.getQuestionId()))
                .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_RECOMMENDATION_NOT_FOUND));
        if (!item.isOwnedBy(command.userId())
                && !unlockRepository.existsByItemIdAndUserId(item.getId(), command.userId())) {
            throw new BusinessException(ItemErrorCode.ITEM_ACCUSE_NOT_UNLOCKED);
        }
        return accuse(Item.TABLE_NAME, item.getId(), item.getUserId(), null, command);
    }

    @Override
    @Transactional
    public AccuseResponse accuseComment(CreateItemAccuseCommand command) {
        ItemComment comment = commentRepository.findById(command.targetId())
                .filter(found -> !found.isDeleted())
                .filter(found -> isPublicQuestion(found.getQuestionId()))
                .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_COMMENT_NOT_FOUND));
        return accuse(ItemComment.TABLE_NAME, comment.getId(), comment.getUserId(), comment.getContent(), command);
    }

    private boolean isPublicQuestion(Long questionId) {
        return questionRepository.findById(questionId).filter(ItemQuestion::isPublic).isPresent();
    }

    /**
     * 대상의 작성자를 신고받은 회원(targetUserId)으로 함께 넘긴다. 자기 글 신고 검사도 accuse가 이 값으로 한다.
     * content는 신고 당시의 글이다. 작성자가 고칠 수 있는 댓글만 넘기고, 질문 글·추천 아이템은 수정 기능이 없어 null로 넘긴다
     */
    private AccuseResponse accuse(String target, Long targetId, Long targetUserId, String content,
                                  CreateItemAccuseCommand command) {
        return accuseService.accuse(new CreateAccuseCommand(target, targetId, targetUserId,
                command.userId(), command.reason(), command.description(), content));
    }
}
