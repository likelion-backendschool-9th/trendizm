package com.trendizm.backend.member.domain;

import java.util.List;

/**
 * 처음 넣는 사용자화 정보 질문 10개 (#142). 주상님이 만든 /signup/further 화면의 질문을 그대로 옮겼다.
 * 서버를 켤 때 further_questions가 비어 있으면 이 목록으로 채운다. 이미 있으면 건드리지 않으므로,
 * 질문을 고치려면 DB를 직접 고치거나(관리자 화면은 아직 없다) 테이블을 비운 뒤 다시 켠다.
 */
public final class FurtherQuestionCatalog {

    /** 다른 도메인에 넘기는 질문 (MemberService.findProfiles) */
    public static final String AGE_GROUP = "ageGroup";
    public static final String GENDER = "gender";
    public static final String MBTI = "mbti";

    /**
     * @param noAnswer 답하지 않겠다는 선택지. options 중에 있어야 하고 없으면 null
     */
    public record Question(String code, String title, String hint, boolean multiple, int minSelect,
                           List<String> options, String noAnswer) {
    }

    public static final List<Question> QUESTIONS = List.of(
            new Question("hobbies", "취미는 무엇인가요?", "최소 5개 이상 선택해주세요.", true, 5, List.of(
                    "독서", "요리", "사진·영상", "그림·창작", "공연·전시", "운동·스포츠", "러닝·등산", "게임", "여행", "쇼핑",
                    "수집", "캠핑", "음악 감상", "악기 연주", "영화·드라마 감상", "맛집 탐방", "카페 투어", "커뮤니티 활동",
                    "반려동물 돌봄", "DIY"), null),
            new Question("interests", "요즘 관심사는 무엇인가요?", "아래 리스트 중에서 3개 이상 선택해주세요.", true, 3, List.of(
                    "밈·인터넷 문화", "음악", "게임", "영화·드라마", "웹툰", "패션", "뷰티", "음식", "여행", "운동", "반려동물",
                    "인테리어", "테크", "경제·투자", "육아·가족", "책·지식"), null),
            new Question("platforms", "자주 쓰는 플랫폼은 어디인가요?", "쓰는 곳을 모두 선택해주세요.", true, 1, List.of(
                    "YouTube", "Instagram", "TikTok", "Threads", "X", "네이버 클립", "OTT", "온라인 커뮤니티", "기타"), null),
            new Question("formats", "어떤 형식의 콘텐츠를 즐겨 보나요?", "즐겨 보는 형식을 모두 선택해주세요.", true, 1, List.of(
                    "숏폼", "롱폼", "이미지·짤", "글", "웹툰", "라이브 방송", "팟캐스트"), null),
            new Question("genres", "어떤 장르를 좋아하나요?", "3개 이상 선택해주세요.", true, 3, List.of(
                    "예능", "드라마", "영화", "애니메이션", "스포츠", "게임", "교육·정보", "음악", "웹툰", "브이로그", "먹방·요리",
                    "뉴스·시사"), null),
            new Question("productCategories", "어떤 물건에 관심이 많나요?", "트렌드 아이템 추천에 쓰여요. 1개 이상 선택해주세요.",
                    true, 1, List.of("패션", "뷰티", "인테리어", "전자기기", "식품", "여행 상품", "취미 용품", "재테크"), null),
            new Question(AGE_GROUP, "연령대를 알려주세요.", "하나만 선택해주세요.", false, 1, List.of(
                    "10대", "20대 초반", "20대 후반", "30대", "40대", "50대 이상", "선택 안 함"), "선택 안 함"),
            new Question(GENDER, "성별을 알려주세요.", "하나만 선택해주세요.", false, 1, List.of(
                    "여성", "남성", "논바이너리", "기타", "응답하지 않음"), "응답하지 않음"),
            new Question(MBTI, "MBTI는 무엇인가요?", "후기를 남길 때 나와 비슷한 사람들의 평가를 찾는 데 쓰여요. 하나만 선택해주세요.",
                    false, 1, List.of("ISTJ", "ISFJ", "INFJ", "INTJ", "ISTP", "ISFP", "INFP", "INTP", "ESTP", "ESFP", "ENFP",
                            "ENTP", "ESTJ", "ESFJ", "ENFJ", "ENTJ", "모름·선택 안 함"), "모름·선택 안 함"),
            new Question("occupation", "어떤 일을 하고 있나요?", "가장 가까운 것을 하나만 선택해주세요.", false, 1, List.of(
                    "학생", "취업 준비", "개발·IT", "디자인", "콘텐츠·미디어", "교육", "의료·보건", "금융", "제조·기술", "서비스",
                    "공공", "영업·마케팅", "자영업", "프리랜서", "기타"), null));

    private FurtherQuestionCatalog() {
    }
}
