package com.mechboard.input

/**
 * Small on-device Korean word list for word suggestions while typing Hangul.
 * All data is static and built into the app. Typed text is never stored or sent.
 */
object KoreanText {

    /** Common Korean words in frequency order. */
    private val words: List<String> = listOf(
        "안녕하세요", "감사합니다", "고맙습니다", "미안합니다", "죄송합니다",
        "괜찮아요", "좋아요", "아니요", "네", "그래요",
        "한국", "한국어", "일본", "일본어", "중국", "중국어", "영어", "미국",
        "사람", "친구", "가족", "어머니", "아버지", "부모님", "형", "누나", "언니", "오빠", "동생",
        "아이", "어린이", "학생", "선생님", "학교", "대학교", "회사", "직장", "집", "방",
        "길", "차", "버스", "지하철", "기차", "비행기", "자동차", "택시", "역", "공항",
        "음식", "물", "커피", "차", "밥", "빵", "과일", "고기", "생선", "김치", "라면",
        "시간", "오늘", "내일", "어제", "아침", "점심", "저녁", "밤", "주말", "생일",
        "월요일", "화요일", "수요일", "목요일", "금요일", "토요일", "일요일",
        "하나", "둘", "셋", "넷", "다섯", "일", "이", "삼", "사", "오",
        "전화", "컴퓨터", "인터넷", "메시지", "사진", "영화", "음악", "책", "신문", "편지",
        "공부", "숙제", "시험", "일", "회의", "계획", "문제", "질문", "대답", "생각",
        "마음", "사랑", "행복", "건강", "날씨", "비", "눈", "바람", "해", "달", "하늘", "바다", "산", "강",
        "꽃", "나무", "개", "고양이", "새", "물고기",
        "빨리", "천천히", "많이", "조금", "아주", "정말", "다시", "함께", "지금",
        "여기", "거기", "저기", "어디", "무엇", "누구", "언제", "왜", "어떻게",
        "그리고", "하지만", "그래서", "감사", "부탁", "주세요", "있습니다", "없습니다",
        "합니다", "입니다", "가다", "오다", "보다", "먹다", "마시다", "자다", "일하다", "공부하다",
        "좋다", "크다", "작다", "많다", "적다", "새롭다", "오래되다", "예쁘다", "멋있다"
    ).distinct()

    /** Up to [limit] words that start with the typed Hangul text. Exact matches are skipped. */
    fun suggestionsFor(prefix: String, limit: Int = 3): List<String> {
        if (prefix.isEmpty() || limit <= 0) return emptyList()
        val found = ArrayList<String>(limit)
        for (word in words) {
            if (word.length > prefix.length && word.startsWith(prefix)) {
                found.add(word)
                if (found.size >= limit) break
            }
        }
        return found
    }
}
