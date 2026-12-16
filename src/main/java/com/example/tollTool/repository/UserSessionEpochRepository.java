package com.example.tollTool.repository;

import com.example.tollTool.entity.UserSessionEpoch;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserSessionEpochRepository extends JpaRepository<UserSessionEpoch, String> { }
