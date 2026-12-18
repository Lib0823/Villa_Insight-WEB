package com.villainsight.sample;

import com.villainsight.sample.SampleWorld.SampleBuilding;
import com.villainsight.sample.SampleWorld.SampleDong;
import com.villainsight.sample.SampleWorld.SampleUnit;
import com.villainsight.trade.domain.TradeKind;
import com.villainsight.trade.domain.TradeRecord;
import com.villainsight.trade.infra.TradeSourceClient;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import lombok.RequiredArgsConstructor;

/** 샘플 세계에서 실거래를 만든다. (kind, 시군구, 월)이 같으면 항상 같은 결과. */
@RequiredArgsConstructor
public class SampleTradeClient implements TradeSourceClient {

    private final SampleWorld world;

    @Override
    public List<TradeRecord> fetch(TradeKind kind, String lawdCd, YearMonth ym) {
        YearMonth now = YearMonth.now();
        if (ym.isAfter(now)) {
            return List.of();
        }
        int monthsAgo = (int) ChronoUnit.MONTHS.between(ym, now);
        List<TradeRecord> records = new ArrayList<>();
        for (SampleDong dong : world.dongsInSgg(lawdCd)) {
            Random rnd = new Random(Objects.hash(world.seed(), kind.name(), dong.region().getAdmCd(), ym.toString()));
            int count = poisson(rnd, dong.monthlyActivity() * activityFactor(kind));
            for (int i = 0; i < count; i++) {
                TradeRecord r = trade(kind, dong, rnd, ym, ym.lengthOfMonth(), monthsAgo);
                // 이번 달은 어제까지 신고된 것만 보이게 해 매일 조금씩 새 거래가 들어오는 것처럼 동작한다
                if (r.dealDate().isBefore(LocalDate.now())) {
                    records.add(r);
                }
            }
        }
        return records;
    }

    private TradeRecord trade(TradeKind kind, SampleDong dong, Random rnd, YearMonth ym, int maxDay, int monthsAgo) {
        SampleBuilding b = dong.buildings().get(rnd.nextInt(dong.buildings().size()));
        SampleUnit u = b.units().get(rnd.nextInt(b.units().size()));
        double ppm2 = dong.villaPpm2At(monthsAgo) * (0.88 + rnd.nextDouble() * 0.24) * ageFactor(b.buildYear())
                * (u.floor() < 0 ? 0.75 : 1.0);
        String name = b.name();
        String houseType = b.mainUse().equals("연립주택") ? "연립" : "다세대";
        double area = u.area();
        if (kind == TradeKind.APT_SALE) {
            ppm2 *= dong.aptMultiplier();
            area = 59 + rnd.nextInt(3) * 25 + rnd.nextDouble();
            name = dong.region().getAdmNm().replaceAll("[0-9]", "") + " 래미안";
            houseType = null;
        } else if (kind == TradeKind.OFFICETEL_SALE || kind == TradeKind.OFFICETEL_RENT) {
            ppm2 *= 0.85;
            area = 20 + rnd.nextDouble() * 25;
            name = dong.region().getAdmNm().replaceAll("[0-9]", "") + " 오피스텔";
            houseType = null;
        }
        long salePrice = Math.round(ppm2 * area / 10.0) * 10;
        boolean cancelled = rnd.nextDouble() < 0.03;
        var builder = TradeRecord.builder()
                .kind(kind)
                .sggCd(b.sggCd())
                .umdNm(b.umdNm())
                .jibun(b.jibun())
                .buildingName(name)
                .houseType(houseType)
                .buildYear(b.buildYear())
                .exclusiveArea(BigDecimal.valueOf(area).setScale(2, RoundingMode.HALF_UP))
                .landArea(BigDecimal.valueOf(area * 0.6).setScale(2, RoundingMode.HALF_UP))
                .floor(u.floor())
                .dealDate(ym.atDay(1 + rnd.nextInt(maxDay)))
                .dealingType(rnd.nextDouble() < 0.8 ? "중개거래" : "직거래")
                .cancelled(cancelled)
                .cancelDate(cancelled ? ym.atEndOfMonth() : null);
        if (kind.isRent()) {
            boolean jeonse = rnd.nextDouble() < 0.45;
            long deposit;
            long monthly;
            if (jeonse) {
                deposit = Math.round(salePrice * (0.6 + rnd.nextDouble() * 0.25) / 100.0) * 100;
                monthly = 0;
            } else {
                deposit = (1 + rnd.nextInt(5)) * 1000L;
                double annualRent = salePrice * dong.rentYield() * (0.9 + rnd.nextDouble() * 0.2);
                monthly = Math.max(20, Math.round(annualRent / 12.0 - deposit * 0.055 / 12.0));
            }
            builder.deposit(deposit).monthlyRent(monthly).contractType(rnd.nextDouble() < 0.7 ? "신규" : "갱신");
        } else {
            builder.price(salePrice);
        }
        return builder.build();
    }

    private static double activityFactor(TradeKind kind) {
        return switch (kind) {
            case VILLA_SALE -> 1.0;
            case VILLA_RENT -> 1.8;
            case APT_SALE -> 0.8;
            case OFFICETEL_SALE -> 0.3;
            case OFFICETEL_RENT -> 0.6;
        };
    }

    private static double ageFactor(int buildYear) {
        int age = LocalDate.now().getYear() - buildYear;
        return age <= 5 ? 1.2 : age <= 15 ? 1.05 : age <= 28 ? 0.95 : 0.88;
    }

    private static int poisson(Random rnd, double lambda) {
        double l = Math.exp(-lambda);
        int k = 0;
        double p = 1.0;
        do {
            k++;
            p *= rnd.nextDouble();
        } while (p > l);
        return k - 1;
    }
}
