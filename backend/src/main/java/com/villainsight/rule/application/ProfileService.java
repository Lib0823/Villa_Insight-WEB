package com.villainsight.rule.application;

import com.villainsight.rule.api.dto.RuleDtos.Option;
import com.villainsight.rule.api.dto.RuleDtos.ProfileUpdate;
import com.villainsight.rule.api.dto.RuleDtos.ProfileView;
import com.villainsight.rule.domain.UserProfile;
import com.villainsight.rule.domain.UserProfileRepository;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProfileService {

    private final UserProfileRepository repository;

    @Transactional(readOnly = true)
    public UserProfile current() {
        return repository.findById(UserProfile.SINGLETON_ID)
                .orElseThrow(() -> new IllegalStateException("user_profile 기본 행이 없습니다"));
    }

    @Transactional(readOnly = true)
    public ProfileView view() {
        return toView(current());
    }

    @Transactional
    public ProfileView update(ProfileUpdate u) {
        UserProfile p = current();
        p.update(u.houseHolding(), u.officetelDisposal(), u.priceBand(), u.holdPlan(), u.firstTimeBuyer(),
                u.annualIncome());
        return toView(p);
    }

    private ProfileView toView(UserProfile p) {
        return new ProfileView(p.getHouseHolding(), p.getOfficetelDisposal(), p.getPriceBand(), p.getHoldPlan(),
                p.getFirstTimeBuyer(), p.getAnnualIncome(),
                options(UserProfile.HouseHolding.values(), UserProfile.HouseHolding::label),
                options(UserProfile.OfficetelDisposal.values(), UserProfile.OfficetelDisposal::label),
                options(UserProfile.PriceBand.values(), UserProfile.PriceBand::label),
                options(UserProfile.HoldPlan.values(), UserProfile.HoldPlan::label),
                options(UserProfile.FirstTimeBuyer.values(), UserProfile.FirstTimeBuyer::label));
    }

    private static <E extends Enum<E>> List<Option> options(E[] values, Function<E, String> label) {
        return Arrays.stream(values).map(v -> new Option(v.name(), label.apply(v))).toList();
    }
}
