package com.tutornet.profile.application.port.in.dto;

public final class Responses {
    private Responses() {}

    public record Mine(
            String profileId,
            String userId,
            String fullName,
            String onboardingStatus,
            String bio,
            String avatarUrl,
            Location location,
            java.util.List<EducationSummary> educations,
            MineLearner learner,
            MineTutor tutor,
            String createdAt,
            String updatedAt) {}

    public record Location(String id, String province, String district) {}

    public record Education(
            String institutionName,
            String degree,
            String fieldOfStudy,
            Integer startYear,
            Integer endYear,
            String description,
            String id,
            String createdAt,
            String updatedAt,
            String userProfileId) {}

    public record MineLearner(String currentGrade, String visibility, java.util.List<String> missingFields) {}

    public record MineTutor(
            Integer experienceYears,
            String teachingMode,
            String verificationStatus,
            java.util.List<ExperienceSummary> experiences,
            java.util.List<CertificateSummary> certificates,
            java.util.List<RateSummary> rates,
            String currency,
            java.util.List<Location> teachingAreas,
            String visibility,
            java.util.List<String> missingFields) {}

    public record Experience(
            String title,
            String organization,
            String description,
            String startDate,
            String endDate,
            String id,
            String createdAt,
            String updatedAt,
            String tutorProfileId) {}

    public record Certificate(
            String certificateName,
            String issuer,
            String id,
            String createdAt,
            String updatedAt,
            String tutorProfileId,
            String verificationStatus,
            String verifiedByUserId,
            String verifiedAt,
            String fileUrl) {}

    public record Rate(
            String id, String billingUnit, java.math.BigDecimal amount, String createdAt, String updatedAt) {}

    public record PublicTutor(
            String userId,
            String fullName,
            String bio,
            String avatarUrl,
            Location location,
            java.util.List<EducationSummary> educations,
            PublicTutorTutor tutor) {}

    public record PublicTutorTutor(
            Integer experienceYears,
            String teachingMode,
            String verificationStatus,
            java.util.List<ExperienceSummary> experiences,
            java.util.List<CertificateSummary> certificates,
            java.util.List<RateSummary> rates,
            String currency,
            java.util.List<Location> teachingAreas) {}

    public record PublicLearner(
            String userId,
            String fullName,
            String bio,
            String avatarUrl,
            Location location,
            java.util.List<EducationSummary> educations,
            PublicLearnerLearner learner) {}

    public record PublicLearnerLearner(String currentGrade) {}

    public record Avatar(String avatarUrl) {}

    public record FileUrl(String url, String expiresAt) {}

    public record Verification(String verificationStatus) {}

    public record Projection(String userId, Boolean tutorPublic, PublicTutor tutor) {}

    public record AdminProfileSummaryPage(
            java.util.List<AdminProfileSummary> items, Integer page, Integer size, Boolean hasNext) {}

    public record AdminProfileSummary(String id, String userId, String fullName, String verificationStatus) {}

    public record AdminCertificatePage(
            java.util.List<AdminCertificateSummary> items, Integer page, Integer size, Boolean hasNext) {}

    public record AdminCertificate(
            String id,
            String userId,
            String certificateName,
            String issuer,
            String verificationStatus,
            String verifiedByUserId,
            String verifiedAt,
            String createdAt,
            String updatedAt) {}

    public record EducationSummary(
            String id,
            String institutionName,
            String degree,
            String fieldOfStudy,
            Integer startYear,
            Integer endYear,
            String description) {}

    public record ExperienceSummary(
            String id, String title, String organization, String description, String startDate, String endDate) {}

    public record CertificateSummary(
            String id, String certificateName, String issuer, String verificationStatus, String fileUrl) {}

    public record RateSummary(String id, String billingUnit, java.math.BigDecimal amount) {}

    public record AdminCertificateSummary(
            String id,
            String userId,
            String certificateName,
            String issuer,
            String verificationStatus,
            String verifiedByUserId,
            String verifiedAt) {}
}
