package kyofishing.util;

import kyofishing.lang.KyoLang;
import net.minecraft.server.level.ServerPlayer;

public class MoneyFormatter {

  public static String format(long totalHao) {
    return formatLocale("en_us", totalHao);
  }

  public static String format(ServerPlayer player, long totalHao) {
    return formatLocale(KyoLang.resolveLocale(player), totalHao);
  }

  public static String formatLocale(String locale, long totalHao) {
    long xu = totalHao / 1000L;
    long hao = totalHao % 1000L;

    if (xu > 0 && hao > 0) {
      return KyoLang.trLocale(locale, "currency.xu_hao",
              "{xu}", String.format("%,d", xu),
              "{hao}", String.format("%,d", hao));
    } else if (xu > 0) {
      return KyoLang.trLocale(locale, "currency.xu",
              "{xu}", String.format("%,d", xu));
    } else {
      return KyoLang.trLocale(locale, "currency.hao",
              "{hao}", String.format("%,d", hao));
    }
  }
}