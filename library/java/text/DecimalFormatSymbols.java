package java.text;

import java.io.Serializable;
import java.util.Currency;
import java.util.Locale;
import java.util.Objects;
import sun.util.resources.Numbers;

public class DecimalFormatSymbols implements Cloneable, Serializable {
    private static final long serialVersionUID = 5772796243397350300L;

    private char zeroDigit;
    private char groupingSeparator;
    private char decimalSeparator;
    private char perMill;
    private char percent;
    private char digit = '#';
    private char patternSeparator;
    private String infinity;
    private String NaN;
    private char minusSign;
    /** Some locales also have marks for the direction of the text in these. */
    String perMillText, percentText, minusSignText;
    private String currencySymbol;
    private String intlCurrencySymbol;
    private char monetarySeparator;
    private char monetaryGroupingSeparator;
    private String exponentialSeparator;
    private final Locale locale;
    private Currency currency;

    public DecimalFormatSymbols() {
        this(Locale.getDefault(Locale.Category.FORMAT));
    }

    public DecimalFormatSymbols(Locale locale) {
        this.locale = locale;
        Numbers numbers = Numbers.of(locale);
        zeroDigit = numbers.sign(0);
        decimalSeparator = numbers.sign(1);
        groupingSeparator = numbers.sign(2);
        percent = numbers.sign(3);
        perMill = numbers.sign(4);
        minusSign = numbers.sign(5);
        monetarySeparator = numbers.sign(6);
        monetaryGroupingSeparator = numbers.sign(7);
        patternSeparator = numbers.sign(8);
        infinity = numbers.symbol(1);
        NaN = numbers.symbol(2);
        exponentialSeparator = numbers.symbol(3);
        percentText = numbers.symbol(4);
        perMillText = numbers.symbol(5);
        minusSignText = numbers.symbol(6);
        String code = Numbers.currency(locale.getCountry());
        boolean hasMoney = code != null && !code.equals("---");
        currency = Currency.getInstance(hasMoney ? code : "XXX");
        intlCurrencySymbol = currency.getCurrencyCode();
        currencySymbol = hasMoney ? currency.getSymbol(locale) : "\u00a4";
    }

    public static Locale[] getAvailableLocales() {
        return NumberFormat.getAvailableLocales();
    }

    public static final DecimalFormatSymbols getInstance() {
        return new DecimalFormatSymbols();
    }

    public static final DecimalFormatSymbols getInstance(Locale locale) {
        return new DecimalFormatSymbols(locale);
    }

    public char getZeroDigit() {
        return zeroDigit;
    }

    public void setZeroDigit(char zeroDigit) {
        this.zeroDigit = zeroDigit;
    }

    public char getGroupingSeparator() {
        return groupingSeparator;
    }

    public void setGroupingSeparator(char groupingSeparator) {
        this.groupingSeparator = groupingSeparator;
    }

    public char getDecimalSeparator() {
        return decimalSeparator;
    }

    public void setDecimalSeparator(char decimalSeparator) {
        this.decimalSeparator = decimalSeparator;
    }

    public char getPerMill() {
        return perMill;
    }

    public void setPerMill(char perMill) {
        this.perMill = perMill;
        perMillText = String.valueOf(perMill);
    }

    public char getPercent() {
        return percent;
    }

    public void setPercent(char percent) {
        this.percent = percent;
        percentText = String.valueOf(percent);
    }

    public char getDigit() {
        return digit;
    }

    public void setDigit(char digit) {
        this.digit = digit;
    }

    public char getPatternSeparator() {
        return patternSeparator;
    }

    public void setPatternSeparator(char patternSeparator) {
        this.patternSeparator = patternSeparator;
    }

    public String getInfinity() {
        return infinity;
    }

    public void setInfinity(String infinity) {
        this.infinity = infinity;
    }

    public String getNaN() {
        return NaN;
    }

    public void setNaN(String NaN) {
        this.NaN = NaN;
    }

    public char getMinusSign() {
        return minusSign;
    }

    public void setMinusSign(char minusSign) {
        this.minusSign = minusSign;
        minusSignText = String.valueOf(minusSign);
    }

    public String getCurrencySymbol() {
        return currencySymbol;
    }

    public void setCurrencySymbol(String currency) {
        currencySymbol = currency;
    }

    public String getInternationalCurrencySymbol() {
        return intlCurrencySymbol;
    }

    public void setInternationalCurrencySymbol(String currencyCode) {
        intlCurrencySymbol = currencyCode;
        currency = null;
        if (currencyCode == null) return;
        try {
            currency = Currency.getInstance(currencyCode);
            currencySymbol = currency.getSymbol(locale);
        } catch (IllegalArgumentException e) {
            // Not a currency that is known.
        }
    }

    public Currency getCurrency() {
        return currency;
    }

    public void setCurrency(Currency currency) {
        this.currency = Objects.requireNonNull(currency);
        intlCurrencySymbol = currency.getCurrencyCode();
        currencySymbol = currency.getSymbol(locale);
    }

    public char getMonetaryDecimalSeparator() {
        return monetarySeparator;
    }

    public void setMonetaryDecimalSeparator(char sep) {
        monetarySeparator = sep;
    }

    public String getExponentSeparator() {
        return exponentialSeparator;
    }

    public void setExponentSeparator(String exp) {
        exponentialSeparator = Objects.requireNonNull(exp);
    }

    public char getMonetaryGroupingSeparator() {
        return monetaryGroupingSeparator;
    }

    public void setMonetaryGroupingSeparator(char monetaryGroupingSeparator) {
        this.monetaryGroupingSeparator = monetaryGroupingSeparator;
    }

    public Object clone() {
        try {
            return super.clone();
        } catch (CloneNotSupportedException e) {
            throw new Error(e);
        }
    }

    public boolean equals(Object obj) {
        if (obj == null || getClass() != obj.getClass()) return false;
        DecimalFormatSymbols other = (DecimalFormatSymbols) obj;
        return zeroDigit == other.zeroDigit && groupingSeparator == other.groupingSeparator && decimalSeparator == other.decimalSeparator && percent == other.percent && perMill == other.perMill
            && digit == other.digit && minusSign == other.minusSign && patternSeparator == other.patternSeparator && infinity.equals(other.infinity) && NaN.equals(other.NaN)
            && currencySymbol.equals(other.currencySymbol) && intlCurrencySymbol.equals(other.intlCurrencySymbol) && currency == other.currency && monetarySeparator == other.monetarySeparator
            && monetaryGroupingSeparator == other.monetaryGroupingSeparator && exponentialSeparator.equals(other.exponentialSeparator) && locale.equals(other.locale);
    }

    public int hashCode() {
        return Objects.hash(zeroDigit, groupingSeparator, decimalSeparator, percent, perMill, digit, minusSign, patternSeparator, infinity, NaN, currencySymbol, currency, monetarySeparator, exponentialSeparator, locale);
    }
}
