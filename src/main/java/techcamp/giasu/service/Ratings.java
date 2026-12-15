package techcamp.giasu.service;

import java.util.Locale;
import org.springframework.stereotype.Component;
import techcamp.giasu.model.Review;
import techcamp.giasu.model.TutorProfile;
import techcamp.giasu.repo.Repos.Reviews;

/** Dòng điểm đánh giá trên thẻ gia sư; đánh giá đã bị ẩn không tính. */
@Component("ratings")
public class Ratings {
    private final Reviews reviews;

    public Ratings(Reviews reviews) { this.reviews = reviews; }

    public String text(TutorProfile t) {
        var list = reviews.findByTutorAndHiddenFalseOrderByCreatedAtDesc(t);
        if (list.isEmpty()) return "Chưa có đánh giá";
        double average = list.stream().mapToInt(Review::getStars).average().orElse(0);
        return String.format(Locale.forLanguageTag("vi-VN"), "★ %.1f (%d đánh giá)", average, list.size());
    }
}
