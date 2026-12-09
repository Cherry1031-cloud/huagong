package com.huagong.erp.platform.performance.payroll.service;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 简化版月度工资薪金个税：起征点 5000，按月度税率表速算扣除。
 * 不参与年度累计预扣，适用于中小团队工资测算。
 */
@Service
public class IncomeTaxService {

    private static final BigDecimal THRESHOLD = new BigDecimal("5000.00");

    public BigDecimal monthlyTax(BigDecimal gross, BigDecimal socialInsurance, BigDecimal housingFund) {
        BigDecimal taxable = nz(gross).subtract(nz(socialInsurance)).subtract(nz(housingFund))
                .subtract(THRESHOLD);
        if (taxable.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal rate;
        BigDecimal quickDeduction;
        if (taxable.compareTo(new BigDecimal("3000")) <= 0) {
            rate = new BigDecimal("0.03");
            quickDeduction = BigDecimal.ZERO;
        } else if (taxable.compareTo(new BigDecimal("12000")) <= 0) {
            rate = new BigDecimal("0.10");
            quickDeduction = new BigDecimal("210");
        } else if (taxable.compareTo(new BigDecimal("25000")) <= 0) {
            rate = new BigDecimal("0.20");
            quickDeduction = new BigDecimal("1410");
        } else if (taxable.compareTo(new BigDecimal("35000")) <= 0) {
            rate = new BigDecimal("0.25");
            quickDeduction = new BigDecimal("2660");
        } else if (taxable.compareTo(new BigDecimal("55000")) <= 0) {
            rate = new BigDecimal("0.30");
            quickDeduction = new BigDecimal("4410");
        } else if (taxable.compareTo(new BigDecimal("80000")) <= 0) {
            rate = new BigDecimal("0.35");
            quickDeduction = new BigDecimal("7160");
        } else {
            rate = new BigDecimal("0.45");
            quickDeduction = new BigDecimal("15160");
        }
        return taxable.multiply(rate).subtract(quickDeduction).max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Annual cumulative withholding: tax on year-to-date taxable income minus
     * tax already withheld in previous months.
     */
    public BigDecimal cumulativeTax(BigDecimal ytdTaxable, BigDecimal currentTaxable,
                                    BigDecimal ytdTaxPaid) {
        BigDecimal totalTaxable = nz(ytdTaxable).add(nz(currentTaxable));
        if (totalTaxable.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal rate;
        BigDecimal quickDeduction;
        if (totalTaxable.compareTo(new BigDecimal("36000")) <= 0) {
            rate = new BigDecimal("0.03");
            quickDeduction = BigDecimal.ZERO;
        } else if (totalTaxable.compareTo(new BigDecimal("144000")) <= 0) {
            rate = new BigDecimal("0.10");
            quickDeduction = new BigDecimal("2520");
        } else if (totalTaxable.compareTo(new BigDecimal("300000")) <= 0) {
            rate = new BigDecimal("0.20");
            quickDeduction = new BigDecimal("16920");
        } else if (totalTaxable.compareTo(new BigDecimal("420000")) <= 0) {
            rate = new BigDecimal("0.25");
            quickDeduction = new BigDecimal("31920");
        } else if (totalTaxable.compareTo(new BigDecimal("660000")) <= 0) {
            rate = new BigDecimal("0.30");
            quickDeduction = new BigDecimal("52920");
        } else if (totalTaxable.compareTo(new BigDecimal("960000")) <= 0) {
            rate = new BigDecimal("0.35");
            quickDeduction = new BigDecimal("85920");
        } else {
            rate = new BigDecimal("0.45");
            quickDeduction = new BigDecimal("181920");
        }
        BigDecimal cumulative = totalTaxable.multiply(rate).subtract(quickDeduction)
                .max(BigDecimal.ZERO);
        return cumulative.subtract(nz(ytdTaxPaid)).max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
