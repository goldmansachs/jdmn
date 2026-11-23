
import java.util.*;

@javax.annotation.Generated(value = {"elementInput.ftl", "isForexRateRequired"})
@com.fasterxml.jackson.annotation.JsonPropertyOrder(alphabetic = true)
public class IsForexRateRequiredInput_ implements com.gs.dmn.runtime.ExecutableDRGElementInput {
    private String derivativeType;
    private String taxChargeType;
    private type.TransactionTaxMetaData transactionTaxMetaData;

    public IsForexRateRequiredInput_() {
    }

    public IsForexRateRequiredInput_(com.gs.dmn.runtime.Context input_) {
        if (input_ != null) {
            Object derivativeType = input_.get("http://www.provider.com/dmn/1.1/diagram/1b49e2cbacaf470fb5d093be73afd27e.xml#derivativeType");
            setDerivativeType((String)derivativeType);
            Object taxChargeType = input_.get("http://www.provider.com/dmn/1.1/diagram/1b49e2cbacaf470fb5d093be73afd27e.xml#taxChargeType");
            setTaxChargeType((String)taxChargeType);
            Object transactionTaxMetaData = input_.get("http://www.provider.com/dmn/1.1/diagram/1b49e2cbacaf470fb5d093be73afd27e.xml#transactionTaxMetaData");
            setTransactionTaxMetaData(type.TransactionTaxMetaData.toTransactionTaxMetaData(transactionTaxMetaData));
        }
    }

    public String getDerivativeType() {
        return this.derivativeType;
    }

    public void setDerivativeType(String derivativeType) {
        this.derivativeType = derivativeType;
    }

    public String getTaxChargeType() {
        return this.taxChargeType;
    }

    public void setTaxChargeType(String taxChargeType) {
        this.taxChargeType = taxChargeType;
    }

    public type.TransactionTaxMetaData getTransactionTaxMetaData() {
        return this.transactionTaxMetaData;
    }

    public void setTransactionTaxMetaData(type.TransactionTaxMetaData transactionTaxMetaData) {
        this.transactionTaxMetaData = transactionTaxMetaData;
    }

}
