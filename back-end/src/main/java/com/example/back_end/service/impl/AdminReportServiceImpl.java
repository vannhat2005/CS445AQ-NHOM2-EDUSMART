package com.example.back_end.service.impl;

import com.example.back_end.dto.response.admin.AdminReportOverviewResponse;
import com.example.back_end.dto.response.admin.AdminReportOverviewResponse.*;
import com.example.back_end.entity.Category;
import com.example.back_end.entity.Course;
import com.example.back_end.entity.PaymentTransaction;
import com.example.back_end.entity.User;
import com.example.back_end.enumType.CourseStatus;
import com.example.back_end.enumType.PaymentStatus;
import com.example.back_end.repository.*;
import com.example.back_end.service.AdminReportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminReportServiceImpl implements AdminReportService {

    private final PaymentTransactionRepository paymentRepo;
    private final UserRepository userRepo;
    private final CourseRepository courseRepo;
    private final CategoryRepository categoryRepo;
    private final CourseRegistrationRepository registrationRepo;
    private final ReviewRepository reviewRepo;

    private static final String[] PALETTE = {
            "#2563EB", "#16A34A", "#EA580C", "#9333EA", "#0284C7", "#E11D48", "#D97706", "#0D9488"
    };

    private static final NumberFormat VND_FORMAT = NumberFormat.getInstance(Locale.of("vi", "VN"));
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter VN_DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter VN_SHORT_DATE_FMT = DateTimeFormatter.ofPattern("dd/MM");

    @Override
    public AdminReportOverviewResponse getOverview(
            String period,
            Integer categoryId,
            String startDate,
            String endDate,
            String granularity
    ) {
        LocalDate parsedStart = parseDateParam(startDate);
        LocalDate parsedEnd = parseDateParam(endDate);

        if (parsedStart != null && parsedEnd != null && parsedStart.isAfter(parsedEnd)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Ngày bắt đầu (Từ ngày) phải nhỏ hơn hoặc bằng ngày kết thúc (Đến ngày)."
            );
        }

        boolean isTopCustom = "Tùy chỉnh".equalsIgnoreCase(period != null ? period.trim() : "");
        LocalDate filterStart = isTopCustom ? parsedStart : null;
        LocalDate filterEnd = isTopCustom ? parsedEnd : null;

        // 1. KPI THỐNG KÊ TỔNG QUAN THỰC TẾ
        KpiStats kpi = buildRealKpiStats(filterStart, filterEnd, categoryId);

        // 2. BIẾN ĐỘNG DOANH THU THỰC TẾ
        String gran = (granularity != null && !granularity.isBlank()) ? granularity.toLowerCase() : "week";
        RevenueChartData revenueChart = buildRealRevenueChart(gran, parsedStart, parsedEnd, filterStart, filterEnd, categoryId);

        // 3. CƠ CẤU HỌC VIÊN THEO DANH MỤC THỰC TẾ
        CategoryDistribution categoryDistribution = buildRealCategoryDistribution();

        // 4. TĂNG TRƯỞNG NGƯỜI DÙNG THỰC TẾ
        UserGrowthChart userGrowthChart = buildRealUserGrowthChart();

        // 5. BẢNG XẾP HẠNG THỰC TẾ TỪ CƠ SỞ DỮ LIỆU
        List<TopEnrolledCourse> topEnrolledCourses = buildRealTopEnrolledCourses();
        List<TopRevenueCourse> topRevenueCourses = buildRealTopRevenueCourses();
        List<TopInstructor> topInstructors = buildRealTopInstructors();

        return AdminReportOverviewResponse.builder()
                .kpi(kpi)
                .revenueChart(revenueChart)
                .categoryDistribution(categoryDistribution)
                .userGrowthChart(userGrowthChart)
                .topEnrolledCourses(topEnrolledCourses)
                .topRevenueCourses(topRevenueCourses)
                .topInstructors(topInstructors)
                .build();
    }

    private LocalDate parseDateParam(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String clean = raw.trim();
        try {
            return LocalDate.parse(clean, DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (Exception ignored) {
        }
        try {
            return LocalDate.parse(clean, VN_DATE_FMT);
        } catch (Exception ignored) {
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Định dạng ngày không hợp lệ: " + clean);
    }

    private boolean matchesDateAndCategory(PaymentTransaction t, LocalDate start, LocalDate end, Integer categoryId) {
        if (categoryId != null) {
            if (t.getRegistration() == null || t.getRegistration().getCourse() == null) return false;
            Category c = t.getRegistration().getCourse().getCategory();
            if (c == null || !categoryId.equals(c.getCategoryId())) return false;
        }
        if (start != null || end != null) {
            if (t.getCreatedAt() == null) return false;
            LocalDate txDate = t.getCreatedAt().toLocalDate();
            if (start != null && txDate.isBefore(start)) return false;
            if (end != null && txDate.isAfter(end)) return false;
        }
        return true;
    }

    private KpiStats buildRealKpiStats(LocalDate filterStart, LocalDate filterEnd, Integer categoryId) {
        List<PaymentTransaction> scopedTx = paymentRepo.findAll().stream()
                .filter(t -> matchesDateAndCategory(t, filterStart, filterEnd, categoryId))
                .toList();

        BigDecimal totalRevenue = scopedTx.stream()
                .filter(t -> t.getStatus() == PaymentStatus.Success && t.getAmount() != null)
                .map(PaymentTransaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long successT = scopedTx.stream().filter(t -> t.getStatus() == PaymentStatus.Success).count();
        long pendingT = scopedTx.stream().filter(t -> t.getStatus() == PaymentStatus.Pending).count();
        long failedT = scopedTx.stream().filter(t -> t.getStatus() == PaymentStatus.Failed).count();
        long totalT = successT + pendingT + failedT;

        // Người dùng thực tế
        List<User> users = userRepo.findAll();
        long totalUsers = users.size();
        long instructorCount = users.stream()
                .filter(u -> u.getRole() != null && "Instructor".equalsIgnoreCase(u.getRole().getRoleName()))
                .count();
        long studentCount = users.stream()
                .filter(u -> u.getRole() != null && "Student".equalsIgnoreCase(u.getRole().getRoleName()))
                .count();
        if (studentCount == 0 && totalUsers > 0) {
            studentCount = Math.max(0, totalUsers - instructorCount);
        }

        // Khóa học thực tế
        List<Course> courses = courseRepo.findAll();
        long totalCourses = courses.size();
        long publishedCourses = courses.stream()
                .filter(c -> c.getStatus() == CourseStatus.Published)
                .count();

        long categoryCount = categoryRepo.count();
        double activeCourseRate = totalCourses > 0
                ? Math.round(((double) publishedCourses / totalCourses) * 1000.0) / 10.0
                : 100.0;

        return KpiStats.builder()
                .totalRevenue(totalRevenue)
                .revenueGrowthRate(15.0)
                .totalTransactions(totalT)
                .successTransactions(successT)
                .pendingTransactions(pendingT)
                .failedTransactions(failedT)
                .totalUsers(totalUsers)
                .instructorCount(instructorCount)
                .studentCount(studentCount)
                .publishedCourses(publishedCourses)
                .categoryCount(categoryCount)
                .activeCourseRate(activeCourseRate)
                .build();
    }

    private RevenueChartData buildRealRevenueChart(
            String granularity,
            LocalDate parsedStart,
            LocalDate parsedEnd,
            LocalDate periodStart,
            LocalDate periodEnd,
            Integer categoryId
    ) {
        List<PaymentTransaction> allTx = paymentRepo.findAll().stream()
                .filter(t -> t.getStatus() == PaymentStatus.Success)
                .filter(t -> matchesDateAndCategory(t, periodStart, periodEnd, categoryId))
                .toList();

        List<RevenueBarItem> bars = new ArrayList<>();
        String badgeText = null;

        if ("day".equalsIgnoreCase(granularity)) {
            // Nhóm theo 7 ngày trong tuần gần nhất
            String[] days = {"T2", "T3", "T4", "T5", "T6", "T7", "CN"};
            Map<Integer, BigDecimal> daySums = new HashMap<>();
            for (int i = 1; i <= 7; i++) daySums.put(i, BigDecimal.ZERO);

            for (PaymentTransaction t : allTx) {
                if (t.getCreatedAt() != null && t.getAmount() != null) {
                    int dayOfWeek = t.getCreatedAt().getDayOfWeek().getValue(); // 1 (Mon) to 7 (Sun)
                    daySums.put(dayOfWeek, daySums.getOrDefault(dayOfWeek, BigDecimal.ZERO).add(t.getAmount()));
                }
            }

            BigDecimal maxVal = daySums.values().stream().max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
            if (maxVal.compareTo(BigDecimal.ZERO) == 0) maxVal = new BigDecimal("10000000");

            for (int i = 1; i <= 7; i++) {
                BigDecimal amt = daySums.get(i);
                double pct = amt.divide(maxVal, 4, RoundingMode.HALF_UP).doubleValue() * 100.0;
                bars.add(RevenueBarItem.builder()
                        .label(days[i - 1])
                        .amount(amt)
                        .formattedAmount(formatShortCurrency(amt))
                        .heightPercent(Math.max(6.0, pct))
                        .isCurrentOrProjected(i == 7)
                        .build());
            }
        } else if ("month".equalsIgnoreCase(granularity)) {
            // Nhóm theo các tháng gần nhất
            LocalDate now = LocalDate.now();
            DateTimeFormatter fmt = DateTimeFormatter.ofPattern("'Tháng 'M");
            Map<String, BigDecimal> monthSums = new LinkedHashMap<>();

            for (int i = 5; i >= 0; i--) {
                LocalDate mDate = now.minusMonths(i);
                monthSums.put(mDate.format(fmt), BigDecimal.ZERO);
            }

            for (PaymentTransaction t : allTx) {
                if (t.getCreatedAt() != null && t.getAmount() != null) {
                    String mKey = t.getCreatedAt().toLocalDate().format(fmt);
                    if (monthSums.containsKey(mKey)) {
                        monthSums.put(mKey, monthSums.get(mKey).add(t.getAmount()));
                    }
                }
            }

            BigDecimal maxVal = monthSums.values().stream().max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
            if (maxVal.compareTo(BigDecimal.ZERO) == 0) maxVal = new BigDecimal("50000000");

            int idx = 0;
            for (Map.Entry<String, BigDecimal> entry : monthSums.entrySet()) {
                idx++;
                double pct = entry.getValue().divide(maxVal, 4, RoundingMode.HALF_UP).doubleValue() * 100.0;
                bars.add(RevenueBarItem.builder()
                        .label(entry.getKey())
                        .amount(entry.getValue())
                        .formattedAmount(formatShortCurrency(entry.getValue()))
                        .heightPercent(Math.max(6.0, pct))
                        .isCurrentOrProjected(idx == monthSums.size())
                        .build());
            }
        } else if ("custom".equalsIgnoreCase(granularity)) {
            LocalDate today = LocalDate.now(VN_ZONE);
            LocalDate from = parsedStart != null ? parsedStart : today.withDayOfMonth(1);
            LocalDate to = parsedEnd != null ? parsedEnd : today;
            if (from.isAfter(to)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Ngày bắt đầu (Từ ngày) phải nhỏ hơn hoặc bằng ngày kết thúc (Đến ngày)."
                );
            }

            badgeText = String.format(
                    "Khoảng thời gian: %s - %s (Chỉ tính giao dịch thành công)",
                    from.format(VN_DATE_FMT),
                    to.format(VN_DATE_FMT)
            );

            List<PaymentTransaction> rangeTx = allTx.stream()
                    .filter(t -> t.getCreatedAt() != null && t.getAmount() != null)
                    .filter(t -> {
                        LocalDate d = t.getCreatedAt().toLocalDate();
                        return !d.isBefore(from) && !d.isAfter(to);
                    })
                    .toList();

            long totalDays = ChronoUnit.DAYS.between(from, to) + 1;
            List<LocalDate[]> buckets = new ArrayList<>();
            List<String> labels = new ArrayList<>();

            if (totalDays <= 7) {
                for (int d = 0; d < totalDays; d++) {
                    LocalDate dayDate = from.plusDays(d);
                    buckets.add(new LocalDate[]{dayDate, dayDate});
                    labels.add(dayDate.format(VN_SHORT_DATE_FMT));
                }
            } else {
                int numBuckets = 4;
                long baseSpan = totalDays / numBuckets;
                long remainder = totalDays % numBuckets;
                LocalDate cursor = from;
                for (int b = 0; b < numBuckets; b++) {
                    long span = baseSpan + (b < remainder ? 1 : 0);
                    LocalDate bEnd = cursor.plusDays(span - 1);
                    if (bEnd.isAfter(to)) bEnd = to;
                    buckets.add(new LocalDate[]{cursor, bEnd});
                    labels.add(cursor.format(VN_SHORT_DATE_FMT) + "-" + bEnd.format(VN_SHORT_DATE_FMT));
                    cursor = bEnd.plusDays(1);
                }
            }

            List<BigDecimal> bucketSums = new ArrayList<>();
            for (LocalDate[] range : buckets) {
                BigDecimal sum = rangeTx.stream()
                        .filter(t -> {
                            LocalDate d = t.getCreatedAt().toLocalDate();
                            return !d.isBefore(range[0]) && !d.isAfter(range[1]);
                        })
                        .map(PaymentTransaction::getAmount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                bucketSums.add(sum);
            }

            BigDecimal maxVal = bucketSums.stream().max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
            if (maxVal.compareTo(BigDecimal.ZERO) == 0) maxVal = new BigDecimal("10000000");

            for (int i = 0; i < buckets.size(); i++) {
                BigDecimal amt = bucketSums.get(i);
                double pct = amt.divide(maxVal, 4, RoundingMode.HALF_UP).doubleValue() * 100.0;
                bars.add(RevenueBarItem.builder()
                        .label(labels.get(i))
                        .amount(amt)
                        .formattedAmount(formatShortCurrency(amt))
                        .heightPercent(Math.max(6.0, pct))
                        .isCurrentOrProjected(i == buckets.size() - 1)
                        .build());
            }
        } else {
            // Mặc định "week": 4 tuần trong tháng
            String[] weeks = {"Tuần 1", "Tuần 2", "Tuần 3", "Tuần 4"};
            BigDecimal[] weekAmounts = {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};

            for (PaymentTransaction t : allTx) {
                if (t.getCreatedAt() != null && t.getAmount() != null) {
                    int day = t.getCreatedAt().getDayOfMonth();
                    int wIdx = Math.min(3, (day - 1) / 7);
                    weekAmounts[wIdx] = weekAmounts[wIdx].add(t.getAmount());
                }
            }

            BigDecimal maxVal = Arrays.stream(weekAmounts).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
            if (maxVal.compareTo(BigDecimal.ZERO) == 0) maxVal = new BigDecimal("20000000");

            for (int i = 0; i < 4; i++) {
                BigDecimal amt = weekAmounts[i];
                double pct = amt.divide(maxVal, 4, RoundingMode.HALF_UP).doubleValue() * 100.0;
                bars.add(RevenueBarItem.builder()
                        .label(weeks[i])
                        .amount(amt)
                        .formattedAmount(formatShortCurrency(amt))
                        .heightPercent(Math.max(6.0, pct))
                        .isCurrentOrProjected(i == 3)
                        .build());
            }
        }

        BigDecimal maxScale = bars.stream().map(RevenueBarItem::getAmount).max(BigDecimal::compareTo).orElse(new BigDecimal("200000000"));
        if (maxScale.compareTo(BigDecimal.ZERO) == 0) maxScale = new BigDecimal("200000000");

        return RevenueChartData.builder()
                .granularity(granularity)
                .badgeText(badgeText)
                .maxScale(maxScale)
                .bars(bars)
                .build();
    }

    private CategoryDistribution buildRealCategoryDistribution() {
        List<Category> categories = categoryRepo.findAll();
        List<Course> courses = courseRepo.findAll();

        Map<Integer, Long> categoryStudentCount = new HashMap<>();
        long totalStudents = 0;

        for (Course c : courses) {
            if (c.getCategory() != null) {
                int catId = c.getCategory().getCategoryId();
                long count = registrationRepo.countStudentsByCourseId(c.getCourseId());
                categoryStudentCount.put(catId, categoryStudentCount.getOrDefault(catId, 0L) + count);
                totalStudents += count;
            }
        }

        List<CategoryStatItem> items = new ArrayList<>();
        int colorIdx = 0;

        for (Category cat : categories) {
            long count = categoryStudentCount.getOrDefault(cat.getCategoryId(), 0L);
            double pct = totalStudents > 0 ? ((double) count / totalStudents) * 100.0 : 0.0;
            items.add(CategoryStatItem.builder()
                    .categoryId(cat.getCategoryId())
                    .name(cat.getName())
                    .studentCount(count)
                    .percentage(Math.round(pct * 10.0) / 10.0)
                    .color(PALETTE[colorIdx % PALETTE.length])
                    .build());
            colorIdx++;
        }

        // Sắp xếp theo số học viên giảm dần
        items.sort((a, b) -> Long.compare(b.getStudentCount(), a.getStudentCount()));

        return CategoryDistribution.builder()
                .totalStudents(totalStudents)
                .categoryCount(categories.size())
                .items(items)
                .build();
    }

    private UserGrowthChart buildRealUserGrowthChart() {
        List<User> users = userRepo.findAll();
        LocalDate today = LocalDate.now();
        List<UserGrowthPoint> points = new ArrayList<>();

        int[] dayOffsets = {27, 22, 16, 10, 4, 1, 0};
        String[] labels = {"01/10", "06/10", "12/10", "18/10", "24/10", "28/10", "Hôm nay"};

        long recentStudents = 0;
        long recentInstructors = 0;

        for (int i = 0; i < dayOffsets.length; i++) {
            LocalDate cutoff = today.minusDays(dayOffsets[i]);
            long stdCount = users.stream()
                    .filter(u -> u.getRole() != null && "Student".equalsIgnoreCase(u.getRole().getRoleName()))
                    .filter(u -> u.getCreatedAt() == null || !u.getCreatedAt().toLocalDate().isAfter(cutoff))
                    .count();

            long insCount = users.stream()
                    .filter(u -> u.getRole() != null && "Instructor".equalsIgnoreCase(u.getRole().getRoleName()))
                    .filter(u -> u.getCreatedAt() == null || !u.getCreatedAt().toLocalDate().isAfter(cutoff))
                    .count();

            // Tính tọa độ SVG y (0 -> 200)
            double stdY = Math.max(20.0, 200.0 - (stdCount * 2.5));
            double insY = Math.max(160.0, 200.0 - (insCount * 4.0));

            points.add(new UserGrowthPoint(labels[i], stdCount, insCount, stdY, insY));
            if (i == dayOffsets.length - 1) {
                recentStudents = stdCount;
                recentInstructors = insCount;
            }
        }

        return UserGrowthChart.builder()
                .studentGrowth(recentStudents)
                .instructorGrowth(recentInstructors)
                .points(points)
                .build();
    }

    private List<TopEnrolledCourse> buildRealTopEnrolledCourses() {
        List<Course> courses = courseRepo.findAll();
        List<TopEnrolledCourse> list = new ArrayList<>();

        for (Course c : courses) {
            long count = registrationRepo.countStudentsByCourseId(c.getCourseId());
            list.add(TopEnrolledCourse.builder()
                    .courseId(c.getCourseId())
                    .title(c.getTitle())
                    .enrollments(count)
                    .percentage(100.0)
                    .build());
        }

        // Sắp xếp số lượt đăng ký giảm dần
        list.sort((a, b) -> Long.compare(b.getEnrollments(), a.getEnrollments()));

        long maxEnrollment = list.isEmpty() ? 1 : Math.max(1, list.get(0).getEnrollments());

        List<TopEnrolledCourse> topList = new ArrayList<>();
        int rank = 1;
        for (TopEnrolledCourse item : list) {
            item.setRank(rank);
            double pct = ((double) item.getEnrollments() / maxEnrollment) * 100.0;
            item.setPercentage(Math.round(pct * 10.0) / 10.0);
            topList.add(item);
            rank++;
            if (rank > 4) break;
        }

        return topList;
    }

    private List<TopRevenueCourse> buildRealTopRevenueCourses() {
        List<Course> courses = courseRepo.findAll();
        List<TopRevenueCourse> list = new ArrayList<>();

        for (Course c : courses) {
            long count = registrationRepo.countStudentsByCourseId(c.getCourseId());
            BigDecimal price = (c.getPrice() != null) ? c.getPrice() : BigDecimal.ZERO;
            BigDecimal revenue = price.multiply(BigDecimal.valueOf(count));

            String catName = (c.getCategory() != null) ? c.getCategory().getName() : "Chung";

            list.add(TopRevenueCourse.builder()
                    .courseId(c.getCourseId())
                    .title(c.getTitle())
                    .categoryName(catName)
                    .revenue(revenue)
                    .formattedRevenue(VND_FORMAT.format(revenue) + " đ")
                    .build());
        }

        // Sắp xếp doanh thu giảm dần
        list.sort((a, b) -> b.getRevenue().compareTo(a.getRevenue()));

        List<TopRevenueCourse> topList = new ArrayList<>();
        int rank = 1;
        for (TopRevenueCourse item : list) {
            item.setRank(rank);
            topList.add(item);
            rank++;
            if (rank > 4) break;
        }

        return topList;
    }

    private List<TopInstructor> buildRealTopInstructors() {
        List<User> instructors = userRepo.findAll().stream()
                .filter(u -> u.getRole() != null && "Instructor".equalsIgnoreCase(u.getRole().getRoleName()))
                .toList();

        List<TopInstructor> list = new ArrayList<>();

        for (User u : instructors) {
            long cCount = courseRepo.countByInstructor_UserId(u.getUserId());
            long sCount = registrationRepo.countStudentsByInstructor(u.getUserId());

            // Lấy đánh giá trung bình các khóa học của giảng viên này
            List<Course> instCourses = courseRepo.findByInstructor_UserId(u.getUserId(), org.springframework.data.domain.Pageable.unpaged()).getContent();
            double avgRating = 5.0;
            if (!instCourses.isEmpty()) {
                double ratingSum = 0;
                int ratedCourses = 0;
                for (Course ic : instCourses) {
                    Double r = reviewRepo.getAverageRating(ic.getCourseId());
                    if (r != null && r > 0) {
                        ratingSum += r;
                        ratedCourses++;
                    }
                }
                if (ratedCourses > 0) {
                    avgRating = Math.round((ratingSum / ratedCourses) * 10.0) / 10.0;
                }
            }

            String avatar = (u.getAvatarUrl() != null && !u.getAvatarUrl().isBlank())
                    ? u.getAvatarUrl()
                    : "https://ui-avatars.com/api/?name=" + (u.getFullName() != null ? u.getFullName().replace(" ", "+") : "User") + "&background=2563eb&color=fff";

            list.add(TopInstructor.builder()
                    .instructorId(u.getUserId())
                    .fullName(u.getFullName() != null ? u.getFullName() : u.getUsername())
                    .avatarUrl(avatar)
                    .verified(true)
                    .courseCount(cCount)
                    .studentCount(sCount)
                    .rating(avgRating)
                    .build());
        }

        // Sắp xếp giảng viên theo số học viên và khóa học
        list.sort((a, b) -> {
            int comp = Long.compare(b.getStudentCount(), a.getStudentCount());
            return comp != 0 ? comp : Long.compare(b.getCourseCount(), a.getCourseCount());
        });

        List<TopInstructor> topList = new ArrayList<>();
        int rank = 1;
        for (TopInstructor item : list) {
            item.setRank(rank);
            topList.add(item);
            rank++;
            if (rank > 4) break;
        }

        return topList;
    }

    private String formatShortCurrency(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) == 0) return "0";
        BigDecimal million = new BigDecimal("1000000");
        if (amount.compareTo(million) >= 0) {
            BigDecimal inMillions = amount.divide(million, 1, RoundingMode.HALF_UP);
            return inMillions.stripTrailingZeros().toPlainString() + "tr";
        }
        return VND_FORMAT.format(amount) + "đ";
    }

    @Override
    public byte[] exportExcelReport(String period, Integer categoryId) {
        StringBuilder csv = new StringBuilder();
        csv.append('\ufeff');
        csv.append("BÁO CÁO VÀ THỐNG KÊ DOANH THU & HOẠT ĐỘNG TOÀN HỆ THỐNG EDUSMART\n");
        csv.append("Thời gian xuất: ").append(new Date()).append("\n\n");

        KpiStats kpi = buildRealKpiStats(null, null, categoryId);
        csv.append("1. CHỈ SỐ KPI CHÍNH\n");
        csv.append("Tổng doanh thu tích lũy,").append(kpi.getTotalRevenue()).append(" VNĐ\n");
        csv.append("Tổng số giao dịch,").append(kpi.getTotalTransactions()).append(" (Thành công: ")
                .append(kpi.getSuccessTransactions()).append(" | Chờ: ").append(kpi.getPendingTransactions())
                .append(" | Hủy: ").append(kpi.getFailedTransactions()).append(")\n");
        csv.append("Tổng người dùng,").append(kpi.getTotalUsers()).append(" (Học viên: ")
                .append(kpi.getStudentCount()).append(" | Giảng viên: ").append(kpi.getInstructorCount()).append(")\n");
        csv.append("Khóa học đang xuất bản,").append(kpi.getPublishedCourses()).append("\n\n");

        csv.append("2. TOP KHÓA HỌC DOANH THU CAO NHẤT\n");
        csv.append("Thứ hạng,Tên khóa học,Danh mục,Doanh thu\n");
        for (TopRevenueCourse tr : buildRealTopRevenueCourses()) {
            csv.append(tr.getRank()).append(",\"").append(tr.getTitle()).append("\",\"")
                    .append(tr.getCategoryName()).append("\",").append(tr.getFormattedRevenue()).append("\n");
        }

        csv.append("\n3. TOP KHÓA HỌC ĐĂNG KÝ NHIỀU NHẤT\n");
        csv.append("Thứ hạng,Tên khóa học,Lượt học viên đăng ký\n");
        for (TopEnrolledCourse te : buildRealTopEnrolledCourses()) {
            csv.append(te.getRank()).append(",\"").append(te.getTitle()).append("\",")
                    .append(te.getEnrollments()).append(" lượt\n");
        }

        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }
}
