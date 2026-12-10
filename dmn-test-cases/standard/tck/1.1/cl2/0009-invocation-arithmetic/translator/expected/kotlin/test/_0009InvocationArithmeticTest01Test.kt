
import java.util.*
import java.util.stream.Collectors

@javax.annotation.Generated(value = ["junit.ftl", "", "0009-invocation-arithmetic.dmn"])
class _0009InvocationArithmeticTest01Test : com.gs.dmn.runtime.JavaTimeDMNBaseDecision<Object>() {
    @org.junit.jupiter.api.Test
    fun testCase001_1() {
        val context_ = com.gs.dmn.runtime.ExecutionContextBuilder.executionContext().build()
        val cache_ = context_.getCache()
        // Initialize arguments
        val loan: type.TLoan? = type.TLoanImpl(number("600000"), number("0.0375"), number("360"))
        val fee: kotlin.Number? = number("100")

        // Check 'MonthlyPayment'
        checkValues(number("2878.69354943277"), MonthlyPayment().apply(loan, fee, context_))
    }

    @org.junit.jupiter.api.Test
    fun testCase002_1() {
        val context_ = com.gs.dmn.runtime.ExecutionContextBuilder.executionContext().build()
        val cache_ = context_.getCache()
        // Initialize arguments
        val loan: type.TLoan? = type.TLoanImpl(number("30000"), number("0.0475"), number("60"))
        val fee: kotlin.Number? = number("100")

        // Check 'MonthlyPayment'
        checkValues(number("662.707359373292"), MonthlyPayment().apply(loan, fee, context_))
    }

    @org.junit.jupiter.api.Test
    fun testCase003_1() {
        val context_ = com.gs.dmn.runtime.ExecutionContextBuilder.executionContext().build()
        val cache_ = context_.getCache()
        // Initialize arguments
        val loan: type.TLoan? = type.TLoanImpl(number("600000"), number("0.0399"), number("360"))
        val fee: kotlin.Number? = number("100")

        // Check 'MonthlyPayment'
        checkValues(number("2961.03377700389"), MonthlyPayment().apply(loan, fee, context_))
    }

    @org.junit.jupiter.api.Test
    fun testCase004_1() {
        val context_ = com.gs.dmn.runtime.ExecutionContextBuilder.executionContext().build()
        val cache_ = context_.getCache()
        // Initialize arguments
        val p: kotlin.Number? = number("1")
        val r: kotlin.Number? = number("12")
        val n: kotlin.Number? = number("1")

        // Check 'PMT'
        checkValues(number("2.0"), PMT.instance().apply(p, r, n, context_))
    }

    @org.junit.jupiter.api.Test
    fun testCase005_1() {
        val context_ = com.gs.dmn.runtime.ExecutionContextBuilder.executionContext().build()
        val cache_ = context_.getCache()
        // Initialize arguments
        val p: kotlin.Number? = number("1")
        val n: kotlin.Number? = number("1")
        val r: kotlin.Number? = number("12")

        // Check 'PMT'
        checkValues(number("2.0"), PMT.instance().apply(p, r, n, context_))
    }

    @org.junit.jupiter.api.Test
    fun testCase006_1() {
        val context_ = com.gs.dmn.runtime.ExecutionContextBuilder.executionContext().build()
        val cache_ = context_.getCache()
        // Initialize arguments
        val r: kotlin.Number? = number("12")
        val p: kotlin.Number? = null
        val n: kotlin.Number? = null

        // Check 'PMT'
        checkValues(null, PMT.instance().apply(p, r, n, context_))
    }

    private fun checkValues(expected: Any?, actual: Any?) {
        com.gs.dmn.runtime.Assert.assertEquals(expected, actual)
    }
}
