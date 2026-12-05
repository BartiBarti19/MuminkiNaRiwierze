package com.connectr.app.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.connectr.app.entity.Tag;

public interface TagRepository extends JpaRepository<Tag, UUID> {
}
