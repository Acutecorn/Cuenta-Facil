package com.cuentafacil

import java.util.UUID

internal data class Customer(val id: String = UUID.randomUUID().toString(),val name: String,val phone: String = "",val notes: String = "",val archived: Boolean = false)
internal data class SaleProduct(val description: String,val cents: Long)
internal data class CommercialSale(val id: String = UUID.randomUUID().toString(),val customerId: String?,val timestamp: Long,val products: List<SaleProduct>,val received: Long,val method: String = "Efectivo") {
    val total: Long get() = products.sumOf { it.cents }
    val credit: Long get() = total - received
}
internal data class CommercialPayment(val id: String = UUID.randomUUID().toString(),val customerId: String,val timestamp: Long,val cents: Long,val method: String)
internal data class CommercialLedger(val customers: List<Customer> = emptyList(),val sales: List<CommercialSale> = emptyList(),val payments: List<CommercialPayment> = emptyList()) {
    fun balance(customerId: String): Long = sales.sumOf { if(it.customerId == customerId) it.credit else 0L } - payments.sumOf { if(it.customerId == customerId) it.cents else 0L }
    val outstanding: Long get() = sales.sumOf { it.credit } - payments.sumOf { it.cents }
    val revenue: Long get() = sales.sumOf { it.total }
    val collected: Long get() = sales.sumOf { it.received } + payments.sumOf { it.cents }
    fun addSale(sale: CommercialSale): CommercialLedger {
        require(sale.products.isNotEmpty() && sale.products.size <= 1000)
        require(sale.products.all { it.description.isNotBlank() && it.description.length <= 120 && it.cents in 1..999999999999L })
        require(sale.received in 0..sale.total && sale.timestamp >= 0)
        require(sale.method in paymentMethods)
        require(sale.customerId == null || customers.any { it.id == sale.customerId && !it.archived })
        require(sale.credit == 0L || sale.customerId != null)
        require(sales.none { it.id == sale.id } && payments.none { it.id == sale.id })
        return copy(sales = sales + sale)
    }
    fun addPayment(payment: CommercialPayment): CommercialLedger {
        require(customers.any { it.id == payment.customerId })
        require(payment.cents in 1..balance(payment.customerId) && payment.timestamp >= 0 && payment.method in paymentMethods)
        require(payments.none { it.id == payment.id } && sales.none { it.id == payment.id })
        return copy(payments = payments + payment)
    }
    fun saveCustomer(customer: Customer): CommercialLedger {
        require(customer.name.isNotBlank() && customer.name.length <= 120 && customer.phone.length <= 80 && customer.notes.length <= 1000)
        val old = customers.find { it.id == customer.id }
        require(!customer.archived || balance(customer.id) == 0L)
        return copy(customers = if(old == null) customers + customer else customers.map { if(it.id == customer.id) customer else it })
    }
}
internal val paymentMethods = listOf("Efectivo","Transferencia","Otro")
