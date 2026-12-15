package top.nkbe.niagram.helpers;

import org.junit.BeforeClass;
import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ProfileDateHelperTest {

    private static final long NOW_2026_12_15 = utcSec(2026, 12, 15, 12, 0, 0);
    private static ProfileDateHelper.Model realModel;

    @BeforeClass
    public static void loadRealModel() throws IOException {
        Path assetPath = resolveAssetPath();
        String json = Files.readString(assetPath, StandardCharsets.UTF_8);
        realModel = ProfileDateHelper.parseModel(json);
        assertNotNull("Real id_date.json should parse cleanly", realModel);
    }

    private static Path resolveAssetPath() {
        Path direct = Paths.get("src/main/assets/id_date.json");
        if (Files.exists(direct)) {
            return direct;
        }
        Path fromRoot = Paths.get("TMessagesProj/src/main/assets/id_date.json");
        if (Files.exists(fromRoot)) {
            return fromRoot;
        }
        throw new IllegalStateException("Could not find TMessagesProj/src/main/assets/id_date.json from " + Paths.get("").toAbsolutePath());
    }

    private static long utcSec(int year, int month, int day, int hour, int minute, int second) {
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
        cal.clear();
        cal.set(year, month - 1, day, hour, minute, second);
        return cal.getTimeInMillis() / 1000L;
    }

    private static int utcYear(long sec) {
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
        cal.setTimeInMillis(sec * 1000L);
        return cal.get(Calendar.YEAR);
    }

    private static int utcMonth(long sec) {
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
        cal.setTimeInMillis(sec * 1000L);
        return cal.get(Calendar.MONTH) + 1;
    }

    @Test
    public void realDatasetSatisfiesMonotonicAndCoverageInvariants() {
        assertTrue(realModel.anchors().size() >= 100);
        assertTrue(realModel.dataEnd() >= 1788000000L);
        assertTrue(realModel.idsPerSecond() > 5.0);

        ProfileDateHelper.Anchor prev = null;
        for (ProfileDateHelper.Anchor a : realModel.anchors()) {
            assertFalse("Invalid 2.3B..5.0B gap ID: " + a.id(),
                    a.id() >= 2_300_000_000L && a.id() < 5_000_000_000L);
            assertTrue("low >= launch", a.low() >= realModel.launch());
            assertTrue("low <= date <= high", a.low() <= a.date() && a.date() <= a.high());
            assertTrue("high <= dataEnd", a.high() <= realModel.dataEnd());
            if (prev != null) {
                assertTrue("strictly increasing ID", a.id() > prev.id());
                assertTrue("non-decreasing low", a.low() >= prev.low());
                assertTrue("non-decreasing date", a.date() >= prev.date());
                assertTrue("non-decreasing high", a.high() >= prev.high());
            }
            prev = a;
        }
    }

    @Test
    public void historicalAndRecentEstimatesMatchKnownEras() {
        // ~2014 (ID 15M)
        assertEstimateYearBetween(15_000_000L, 2013, 2014);
        // ~2016 (ID 220M)
        assertEstimateYearBetween(220_000_000L, 2016, 2016);
        // ~2020 (ID 1.3B)
        assertEstimateYearBetween(1_300_000_000L, 2020, 2020);
        // ~2022 (ID 5.4B)
        assertEstimateYearBetween(5_400_000_000L, 2022, 2022);
        // ~2024 (ID 7.3B)
        assertEstimateYearBetween(7_300_000_000L, 2024, 2024);
        // ~2025 (ID 8.2B — previously clamped to > 2024-03-31!)
        ProfileDateHelper.Estimate est82 = ProfileDateHelper.resolve(realModel, 8_200_000_000L, null, 0L, 0L, NOW_2026_12_15);
        assertNotNull(est82);
        assertEquals(2025, utcYear(est82.pointSec()));
        // ~2026 (ID 8.95B)
        ProfileDateHelper.Estimate est895 = ProfileDateHelper.resolve(realModel, 8_950_000_000L, null, 0L, 0L, NOW_2026_12_15);
        assertNotNull(est895);
        assertEquals(2026, utcYear(est895.pointSec()));
    }

    private void assertEstimateYearBetween(long userId, int minYear, int maxYear) {
        ProfileDateHelper.Estimate est = ProfileDateHelper.resolve(realModel, userId, null, 0L, 0L, NOW_2026_12_15);
        assertNotNull(est);
        assertEquals(ProfileDateHelper.Source.ESTIMATE, est.source());
        assertEquals(ProfileDateHelper.Bound.RANGE, est.bound());
        int y = utcYear(est.pointSec());
        assertTrue("Expected year in [" + minYear + ", " + maxYear + "] for ID " + userId + ", got " + y,
                y >= minYear && y <= maxYear);
    }

    @Test
    public void postTableExtrapolationAndFarFutureClampRespectNow() {
        ProfileDateHelper.Estimate nearFuture = ProfileDateHelper.resolve(
                realModel, 9_150_000_000L, null, 0L, 0L, NOW_2026_12_15
        );
        assertNotNull(nearFuture);
        assertEquals(ProfileDateHelper.Bound.RANGE, nearFuture.bound());
        ProfileDateHelper.Anchor last = realModel.anchors().get(realModel.anchors().size() - 1);
        assertTrue(nearFuture.pointSec() > last.date());
        assertTrue(nearFuture.pointSec() <= NOW_2026_12_15);
        assertEquals(NOW_2026_12_15, nearFuture.highSec());
        assertTrue(nearFuture.lowSec() < nearFuture.pointSec());

        ProfileDateHelper.Estimate farFuture = ProfileDateHelper.resolve(
                realModel, 15_000_000_000L, null, 0L, 0L, NOW_2026_12_15
        );
        assertNotNull(farFuture);
        assertTrue(farFuture.pointSec() <= NOW_2026_12_15);
        assertEquals(NOW_2026_12_15, farFuture.highSec());
        assertTrue(farFuture.lowSec() <= farFuture.pointSec());
    }

    @Test
    public void nearTopClockWideningExpandsUpperBoundWhenClockMovesPastDataEnd() {
        ProfileDateHelper.Anchor last = realModel.anchors().get(realModel.anchors().size() - 1);
        long nearTopId = last.id() - 50_000_000L; // well inside frontSpan (500M)

        ProfileDateHelper.Estimate atDataEnd = ProfileDateHelper.resolve(
                realModel, nearTopId, null, 0L, 0L, realModel.dataEnd()
        );
        long laterNow = realModel.dataEnd() + 180L * 86400L;
        ProfileDateHelper.Estimate later = ProfileDateHelper.resolve(
                realModel, nearTopId, null, 0L, 0L, laterNow
        );

        assertNotNull(atDataEnd);
        assertNotNull(later);
        assertTrue("Upper bound should widen as clock advances past dataEnd", later.highSec() > atDataEnd.highSec());
        assertTrue(later.highSec() <= laterNow);
    }

    @Test
    public void reservedAndInvalidUserIdsReturnNull() {
        long[] invalidIds = {
                0L, -1L, -1001234567890L,
                777000L, 333000L, 42777L, 489000L, 489001L,
                708513L, 2666000L, 4244000L, 136817688L, 1087968824L, 1271266957L
        };
        for (long id : invalidIds) {
            assertNull("Expected null for reserved/invalid ID " + id,
                    ProfileDateHelper.resolve(realModel, id, "08.2023", utcSec(2023, 8, 10, 0, 0, 0), utcSec(2023, 8, 12, 0, 0, 0), NOW_2026_12_15));
        }
    }

    @Test
    public void registrationMonthParsingAndFallbackWorkProperly() {
        long[] parsed1 = ProfileDateHelper.parseRegistrationMonth("08.2023", NOW_2026_12_15);
        assertNotNull(parsed1);
        assertEquals(utcSec(2023, 8, 1, 0, 0, 0), parsed1[0]);
        assertEquals(utcSec(2023, 9, 1, 0, 0, 0) - 1L, parsed1[1]);

        long[] parsed2 = ProfileDateHelper.parseRegistrationMonth("8.2023", NOW_2026_12_15);
        assertNotNull(parsed2);
        assertEquals(parsed1[0], parsed2[0]);

        long[] parsed3 = ProfileDateHelper.parseRegistrationMonth(" 12.2013 ", NOW_2026_12_15);
        assertNotNull(parsed3);
        assertEquals(2013, utcYear(parsed3[0]));
        assertEquals(12, utcMonth(parsed3[0]));

        assertNull(ProfileDateHelper.parseRegistrationMonth("13.2023", NOW_2026_12_15));
        assertNull(ProfileDateHelper.parseRegistrationMonth("00.2023", NOW_2026_12_15));
        assertNull(ProfileDateHelper.parseRegistrationMonth("07.2013", NOW_2026_12_15));
        assertNull(ProfileDateHelper.parseRegistrationMonth("abc", NOW_2026_12_15));
        assertNull(ProfileDateHelper.parseRegistrationMonth("01.2028", NOW_2026_12_15));

        ProfileDateHelper.Estimate validEst = ProfileDateHelper.resolve(
                realModel, 6_200_000_000L, "08.2023", 0L, 0L, NOW_2026_12_15
        );
        assertNotNull(validEst);
        assertEquals(ProfileDateHelper.Source.TELEGRAM, validEst.source());
        assertEquals(ProfileDateHelper.Bound.EXACT_MONTH, validEst.bound());

        ProfileDateHelper.Estimate fallbackEst = ProfileDateHelper.resolve(
                realModel, 6_200_000_000L, "13.2023", 0L, 0L, NOW_2026_12_15
        );
        assertNotNull(fallbackEst);
        assertEquals(ProfileDateHelper.Source.ESTIMATE, fallbackEst.source());
    }

    @Test
    public void signupEventPriorityAndCrossCheckWithRegistrationMonth() {
        long aug15 = utcSec(2023, 8, 15, 9, 30, 0);
        // Standalone signup event -> EXACT_DAY
        ProfileDateHelper.Estimate standalone = ProfileDateHelper.resolve(
                realModel, 6_200_000_000L, null, aug15, 0L, NOW_2026_12_15
        );
        assertNotNull(standalone);
        assertEquals(ProfileDateHelper.Source.SIGNUP_EVENT, standalone.source());
        assertEquals(ProfileDateHelper.Bound.EXACT_DAY, standalone.bound());
        assertEquals(aug15, standalone.pointSec());

        // Consistent with PeerSettings.registration_month -> refines to EXACT_DAY
        ProfileDateHelper.Estimate consistent = ProfileDateHelper.resolve(
                realModel, 6_200_000_000L, "08.2023", aug15, 0L, NOW_2026_12_15
        );
        assertNotNull(consistent);
        assertEquals(ProfileDateHelper.Source.SIGNUP_EVENT, consistent.source());
        assertEquals(ProfileDateHelper.Bound.EXACT_DAY, consistent.bound());
        assertEquals(aug15, consistent.pointSec());

        // Contradicts PeerSettings.registration_month (e.g. re-signup / wrong month gap) -> prefer official TELEGRAM month
        long jan2024 = utcSec(2024, 1, 10, 0, 0, 0);
        ProfileDateHelper.Estimate conflict = ProfileDateHelper.resolve(
                realModel, 6_200_000_000L, "08.2023", jan2024, 0L, NOW_2026_12_15
        );
        assertNotNull(conflict);
        assertEquals(ProfileDateHelper.Source.TELEGRAM, conflict.source());
        assertEquals(ProfileDateHelper.Bound.EXACT_MONTH, conflict.bound());
        assertEquals(8, utcMonth(conflict.pointSec()));
    }

    @Test
    public void upperBoundEvidenceNarrowsOrSwitchesToNotLaterThan() {
        ProfileDateHelper.Estimate base = ProfileDateHelper.resolve(
                realModel, 6_200_000_000L, null, 0L, 0L, NOW_2026_12_15
        );
        assertNotNull(base);
        assertFalse(base.narrowed());

        // 1. Observed later than high -> unchanged
        ProfileDateHelper.Estimate laterObs = ProfileDateHelper.resolve(
                realModel, 6_200_000_000L, null, 0L, base.highSec() + 60L * 86400L, NOW_2026_12_15
        );
        assertNotNull(laterObs);
        assertFalse(laterObs.narrowed());
        assertEquals(base.highSec(), laterObs.highSec());

        // 2. Observed strictly inside [low, high] -> narrowed RANGE
        long midInside = base.lowSec() + (base.highSec() - base.lowSec()) / 3L;
        ProfileDateHelper.Estimate insideObs = ProfileDateHelper.resolve(
                realModel, 6_200_000_000L, null, 0L, midInside, NOW_2026_12_15
        );
        assertNotNull(insideObs);
        assertTrue(insideObs.narrowed());
        assertEquals(ProfileDateHelper.Bound.RANGE, insideObs.bound());
        assertEquals(midInside, insideObs.highSec());
        assertTrue(insideObs.pointSec() <= midInside);

        // 3. Observed earlier than low -> NOT_LATER_THAN
        long earlierThanLow = base.lowSec() - 90L * 86400L;
        ProfileDateHelper.Estimate earlierObs = ProfileDateHelper.resolve(
                realModel, 6_200_000_000L, null, 0L, earlierThanLow, NOW_2026_12_15
        );
        assertNotNull(earlierObs);
        assertTrue(earlierObs.narrowed());
        assertEquals(ProfileDateHelper.Bound.NOT_LATER_THAN, earlierObs.bound());
        assertEquals(earlierThanLow, earlierObs.highSec());
        assertEquals(earlierThanLow, earlierObs.pointSec());
    }

    @Test
    public void formattingAndMonthDisplaySafetyAcrossExtremeTimezones() {
        TimeZone orig = TimeZone.getDefault();
        try {
            long startOfAug = utcSec(2023, 8, 1, 0, 0, 0);
            long displaySec = ProfileDateHelper.monthDisplayEpochSec(startOfAug);
            for (String tzId : new String[]{"Etc/GMT+12", "UTC", "Asia/Taipei", "Etc/GMT-14"}) {
                TimeZone tz = TimeZone.getTimeZone(tzId);
                TimeZone.setDefault(tz);
                SimpleDateFormat ym = new SimpleDateFormat("yyyy-MM", Locale.US);
                ym.setTimeZone(tz);
                assertEquals("Timezone " + tzId + " must stay in 2023-08", "2023-08", ym.format(new Date(displaySec * 1000L)));
            }
        } finally {
            TimeZone.setDefault(orig);
        }

        ProfileDateHelper.DateFormatter formatter = new ProfileDateHelper.DateFormatter() {
            private final SimpleDateFormat dayFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            private final SimpleDateFormat ymFmt = new SimpleDateFormat("yyyy-MM", Locale.US);
            {
                dayFmt.setTimeZone(TimeZone.getTimeZone("UTC"));
                ymFmt.setTimeZone(TimeZone.getTimeZone("UTC"));
            }

            @Override
            public String formatDay(long epochSec) {
                return dayFmt.format(new Date(epochSec * 1000L));
            }

            @Override
            public String formatYearMonth(long monthDisplaySec) {
                return ymFmt.format(new Date(monthDisplaySec * 1000L));
            }

            @Override
            public String formatExact(String date) {
                return "EXACT:" + date;
            }

            @Override
            public String formatApprox(String month) {
                return "APPROX:" + month;
            }

            @Override
            public String formatRange(String fromMonth, String toMonth) {
                return "RANGE:" + fromMonth + ".." + toMonth;
            }

            @Override
            public String formatNotLaterThan(String month) {
                return "NLT:" + month;
            }
        };

        assertEquals("EXACT:2023-08-15", ProfileDateHelper.formatEstimate(
                new ProfileDateHelper.Estimate(ProfileDateHelper.Source.SIGNUP_EVENT, ProfileDateHelper.Bound.EXACT_DAY,
                        utcSec(2023, 8, 15, 0, 0, 0), utcSec(2023, 8, 15, 0, 0, 0), utcSec(2023, 8, 15, 0, 0, 0), false),
                formatter));

        assertEquals("EXACT:2023-08", ProfileDateHelper.formatEstimate(
                new ProfileDateHelper.Estimate(ProfileDateHelper.Source.TELEGRAM, ProfileDateHelper.Bound.EXACT_MONTH,
                        utcSec(2023, 8, 15, 0, 0, 0), utcSec(2023, 8, 1, 0, 0, 0), utcSec(2023, 8, 31, 23, 59, 59), false),
                formatter));

        assertEquals("NLT:2022-04", ProfileDateHelper.formatEstimate(
                new ProfileDateHelper.Estimate(ProfileDateHelper.Source.ESTIMATE, ProfileDateHelper.Bound.NOT_LATER_THAN,
                        utcSec(2022, 4, 10, 0, 0, 0), utcSec(2021, 12, 1, 0, 0, 0), utcSec(2022, 4, 10, 0, 0, 0), true),
                formatter));

        assertEquals("APPROX:2021-09", ProfileDateHelper.formatEstimate(
                new ProfileDateHelper.Estimate(ProfileDateHelper.Source.ESTIMATE, ProfileDateHelper.Bound.RANGE,
                        utcSec(2021, 9, 15, 0, 0, 0), utcSec(2021, 9, 2, 0, 0, 0), utcSec(2021, 9, 28, 0, 0, 0), true),
                formatter));

        assertEquals("RANGE:2023-02..2023-07", ProfileDateHelper.formatEstimate(
                new ProfileDateHelper.Estimate(ProfileDateHelper.Source.ESTIMATE, ProfileDateHelper.Bound.RANGE,
                        utcSec(2023, 5, 1, 0, 0, 0), utcSec(2023, 2, 1, 0, 0, 0), utcSec(2023, 7, 15, 0, 0, 0), false),
                formatter));

        assertEquals("24/01", ProfileDateHelper.formatNumericYearMonth(utcSec(2024, 1, 15, 0, 0, 0)));
        assertEquals("25/07", ProfileDateHelper.formatNumericYearMonth(utcSec(2025, 7, 15, 0, 0, 0)));
        assertEquals("23/08/15", ProfileDateHelper.formatNumericYearMonthDay(utcSec(2023, 8, 15, 0, 0, 0)));

        ProfileDateHelper.DateFormatter numericTwFormatter = new ProfileDateHelper.DateFormatter() {
            @Override
            public String formatDay(long epochSec) {
                return ProfileDateHelper.formatNumericYearMonthDay(epochSec);
            }

            @Override
            public String formatYearMonth(long monthDisplaySec) {
                return ProfileDateHelper.formatNumericYearMonth(monthDisplaySec);
            }

            @Override
            public String formatExact(String date) {
                return "註冊於 " + date;
            }

            @Override
            public String formatApprox(String month) {
                return "大約 " + month;
            }

            @Override
            public String formatRange(String fromMonth, String toMonth) {
                return "大約 " + fromMonth + "-" + toMonth;
            }

            @Override
            public String formatNotLaterThan(String month) {
                return "不晚於 " + month;
            }
        };

        assertEquals("大約 24/01-25/07", ProfileDateHelper.formatEstimate(
                new ProfileDateHelper.Estimate(ProfileDateHelper.Source.ESTIMATE, ProfileDateHelper.Bound.RANGE,
                        utcSec(2024, 10, 1, 0, 0, 0), utcSec(2024, 1, 20, 0, 0, 0), utcSec(2025, 7, 5, 0, 0, 0), false),
                numericTwFormatter));
        assertEquals("大約 24/07", ProfileDateHelper.formatEstimate(
                new ProfileDateHelper.Estimate(ProfileDateHelper.Source.ESTIMATE, ProfileDateHelper.Bound.RANGE,
                        utcSec(2024, 7, 15, 0, 0, 0), utcSec(2024, 7, 1, 0, 0, 0), utcSec(2024, 7, 30, 0, 0, 0), true),
                numericTwFormatter));
        assertEquals("註冊於 23/08/15", ProfileDateHelper.formatEstimate(
                new ProfileDateHelper.Estimate(ProfileDateHelper.Source.SIGNUP_EVENT, ProfileDateHelper.Bound.EXACT_DAY,
                        utcSec(2023, 8, 15, 0, 0, 0), utcSec(2023, 8, 15, 0, 0, 0), utcSec(2023, 8, 15, 0, 0, 0), false),
                numericTwFormatter));
    }
}
