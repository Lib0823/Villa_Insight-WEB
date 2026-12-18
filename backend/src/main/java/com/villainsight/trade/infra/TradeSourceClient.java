package com.villainsight.trade.infra;

import com.villainsight.trade.domain.TradeKind;
import com.villainsight.trade.domain.TradeRecord;
import java.time.YearMonth;
import java.util.List;

/** 실거래 원천. live 는 국토부 API, sample 은 결정적 샘플 생성기. */
public interface TradeSourceClient {

    List<TradeRecord> fetch(TradeKind kind, String lawdCd, YearMonth dealYm);
}
