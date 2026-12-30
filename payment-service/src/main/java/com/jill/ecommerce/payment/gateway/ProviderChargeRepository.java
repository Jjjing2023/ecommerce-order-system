package com.jill.ecommerce.payment.gateway;

import org.springframework.data.jpa.repository.JpaRepository;

interface ProviderChargeRepository extends JpaRepository<ProviderCharge, String> {

}