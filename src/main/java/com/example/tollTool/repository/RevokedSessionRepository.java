package com.example.tollTool.repository;

import com.example.tollTool.entity.RevokedSession;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface RevokedSessionRepository extends JpaRepository<RevokedSession, UUID> { }
