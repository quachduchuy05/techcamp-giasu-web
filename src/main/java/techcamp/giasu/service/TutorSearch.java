package techcamp.giasu.service;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import techcamp.giasu.model.*;
import techcamp.giasu.repo.Repos.*;

@Service @Transactional(readOnly = true)
public class TutorSearch {
    private final Tutors tutors;
    private final Reviews reviews;
    public TutorSearch(Tutors tutors, Reviews reviews) { this.tutors = tutors; this.reviews = reviews; }
    public record Filter(String q, String subject, String grade, String area, String program, String building,
                         long maxFee, int minYears, boolean verified, boolean trial, boolean available,
                         Double lat, Double lng, int radius, String sort) {}
    public record Result(TutorProfile tutor, Double distance, double rating, long reviewCount) {}
    public static double approximate(double value) { return Math.round(value * 300) / 300.0; }

    public List<Result> search(Filter f) {
        Matching.requireCoordinates(f.lat(), f.lng());
        Core.require(f.radius() >= 0 && f.radius() <= 100000 && f.maxFee() >= 0, "Khoảng cách hoặc học phí không hợp lệ.");
        var ratings = new HashMap<Long, IntSummaryStatistics>();
        reviews.findAll().stream().filter(r -> !r.isHidden()).forEach(r ->
                ratings.computeIfAbsent(r.getTutor().getId(), k -> new IntSummaryStatistics()).accept(r.getStars()));
        Comparator<Result> order = switch (f.sort()) {
            case "fee" -> Comparator.comparingLong(r -> r.tutor().getFee());
            case "rating" -> Comparator.comparingDouble(Result::rating).reversed();
            case "distance" -> Comparator.comparing(Result::distance, Comparator.nullsLast(Comparator.naturalOrder()));
            default -> Comparator.comparing((Result r) -> !r.tutor().isVerified()).thenComparing(r -> -r.tutor().getExperienceYears());
        };
        String key = f.q().strip().toLowerCase(Locale.ROOT);
        return tutors.findAll().stream().filter(TutorProfile::isListed)
                .filter(t -> !f.available() || t.isAvailable())
                .filter(t -> !f.verified() || t.isVerified())
                .filter(t -> !f.trial() || t.isTrialAccepted())
                .filter(t -> Matching.contains(t.getSubjects(), f.subject()) && Matching.contains(t.getGrades(), f.grade()))
                .filter(t -> Matching.contains(t.getPrograms(), f.program()))
                .filter(t -> f.area().isEmpty() || f.area().equals(t.getArea()))
                .filter(t -> f.building().isEmpty() || f.building().equals(t.getBuilding()))
                .filter(t -> (f.maxFee() == 0 || t.getFee() <= f.maxFee()) && t.getExperienceYears() >= f.minYears())
                .filter(t -> key.isEmpty() || String.join(" ", Objects.toString(t.getAccount().getFullName(), ""),
                        Objects.toString(t.getSubjects(), ""), Objects.toString(t.getGrades(), ""), Objects.toString(t.getPrograms(), ""),
                        Objects.toString(t.getSchool(), ""), Objects.toString(t.getBio(), "")).toLowerCase(Locale.ROOT).contains(key))
                .map(t -> {
                    Double km = t.getLat() == null || t.getLng() == null ? null
                            : Matching.km(f.lat(), f.lng(), approximate(t.getLat()), approximate(t.getLng()));
                    var rating = ratings.getOrDefault(t.getId(), new IntSummaryStatistics());
                    return new Result(t, km, rating.getAverage(), rating.getCount());
                })
                .filter(r -> f.radius() == 0 || (r.distance() != null && r.distance() * 1000 <= f.radius()))
                .sorted(order.thenComparing(r -> r.tutor().getId())).toList();
    }
}
