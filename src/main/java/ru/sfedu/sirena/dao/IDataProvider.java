package ru.sfedu.sirena.dao;

import ru.sfedu.sirena.model.BaseEntity;

import java.util.List;
import java.util.Optional;

public interface IDataProvider {
    void initDataSource();
    boolean saveRecord(BaseEntity entity);
    boolean deleteRecord(Long id);
    Optional<BaseEntity> getRecordById(Long id);
    List<BaseEntity> getAllRecords();
}