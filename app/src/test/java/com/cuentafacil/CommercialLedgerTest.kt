package com.cuentafacil

import org.junit.Assert.*
import org.junit.Test

class CommercialLedgerTest {
    private val customer = Customer(name = "Juan")
    private fun sale(received: Long,customerId: String? = customer.id) =
        CommercialSale(customerId = customerId,timestamp = 1000,products = listOf(SaleProduct("Pan",150000),SaleProduct("Carne",1400000)),received = received)
    @Test fun paidFiadoAndPartial() {
        val ledger = CommercialLedger().saveCustomer(customer).addSale(sale(1550000,null)).addSale(sale(0)).addSale(sale(500000))
        assertEquals(4650000L,ledger.revenue)
        assertEquals(2050000L,ledger.collected)
        assertEquals(2600000L,ledger.balance(customer.id))
        assertEquals(ledger.revenue,ledger.collected+ledger.outstanding)
        val next = ledger.addPayment(CommercialPayment(customerId = customer.id,timestamp = 2000,cents = 1000000,method = "Efectivo"))
        assertEquals(ledger.revenue,next.revenue)
        assertEquals(1600000L,next.outstanding)
        assertEquals(3050000L,next.collected)
    }
    @Test(expected = IllegalArgumentException::class) fun creditRequiresCustomer() {
        CommercialLedger().addSale(sale(0,null))
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsOverpayment() {
        CommercialLedger().saveCustomer(customer).addSale(sale(0)).addPayment(CommercialPayment(customerId = customer.id,timestamp = 2000,cents = 1550001,method = "Efectivo"))
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsDuplicateSale() {
        val s = sale(0)
        CommercialLedger().saveCustomer(customer).addSale(s).addSale(s)
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsDuplicatePayment() {
        val p = CommercialPayment(customerId = customer.id,timestamp = 2000,cents = 100,method = "Efectivo")
        CommercialLedger().saveCustomer(customer).addSale(sale(0)).addPayment(p).addPayment(p)
    }
}
