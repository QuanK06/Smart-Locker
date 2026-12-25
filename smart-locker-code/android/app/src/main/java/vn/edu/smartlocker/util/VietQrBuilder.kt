package vn.edu.smartlocker.util

import java.net.URLEncoder
import vn.edu.smartlocker.BuildConfig

object VietQrBuilder {
    fun buildQuickLinkUrl(amount: Long, paymentCode: String): String {
        val bankBin = BuildConfig.VIETQR_BANK_BIN
        val accountNo = BuildConfig.VIETQR_ACCOUNT_NO
        val accountName = URLEncoder.encode(BuildConfig.VIETQR_ACCOUNT_NAME, "UTF-8")
        val addInfo = URLEncoder.encode(paymentCode, "UTF-8")
        return "https://img.vietqr.io/image/${bankBin}-${accountNo}-compact2.png" +
            "?amount=$amount&addInfo=$addInfo&accountName=$accountName"
    }
}
