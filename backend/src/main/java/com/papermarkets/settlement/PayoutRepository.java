package com.papermarkets.settlement;

import org.springframework.data.jpa.repository.JpaRepository;

interface PayoutRepository extends JpaRepository<Payout, Long> {}
