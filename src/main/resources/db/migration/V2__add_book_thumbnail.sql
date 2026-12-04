-- 외부 API(Kakao) 가 주는 표지 이미지 URL. 직접 등록한 도서나 표지가 없는 도서는 NULL.
ALTER TABLE book ADD COLUMN thumbnail_url VARCHAR(500) NULL AFTER published_year;
