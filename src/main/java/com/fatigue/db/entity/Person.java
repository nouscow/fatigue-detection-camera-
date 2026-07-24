package com.fatigue.db.entity;

import java.time.LocalDateTime;

/**
 * 人员实体类 - 对应 persons 表
 */
public class Person {

    private Long id;
    private String name;
    private String employeeId;
    private String department;
    private String notes;
    /** 人脸特征向量（ArcFace=512维/MobileFaceNet=128维 float32，序列化为 byte[] 存储） */
    private byte[] embedding;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Person() {
    }

    public Person(String name) {
        this.name = name;
    }

    public Person(String name, String employeeId, String department) {
        this.name = name;
        this.employeeId = employeeId;
        this.department = department;
    }

    // ========== Getters & Setters ==========

    public Long getId() {
        return id;
    }
    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }
    public void setName(String name) {
        this.name = name;
    }

    public String getEmployeeId() {
        return employeeId;
    }
    public void setEmployeeId(String employeeId) {
        this.employeeId = employeeId;
    }

    public String getDepartment() {
        return department;
    }
    public void setDepartment(String department) {
        this.department = department;
    }

    public String getNotes() {
        return notes;
    }
    public void setNotes(String notes) {
        this.notes = notes;
    }

    public byte[] getEmbedding() {
        return embedding;
    }
    public void setEmbedding(byte[] embedding) {
        this.embedding = embedding;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    @Override
    public String toString() {
        return String.format("Person{id=%d, name='%s', dept='%s'}", id, name, department);
    }
}
