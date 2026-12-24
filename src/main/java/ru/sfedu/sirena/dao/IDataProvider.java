package ru.sfedu.sirena.dao;

import ru.sfedu.sirena.model.BaseEntity;

import java.util.List;
import java.util.Optional;

public interface IDataProvider {
    /**
     * Инициализирует источник данных (создаёт файл/таблицу/папку).
     */
    void initDataSource();
    /**
     * Сохраняет сущность.
     * @param entity сущность
     * @return true при успехе
     */
    boolean saveRecord(BaseEntity entity);
    /**
     * Удаляет сущность по ID.
     * @param id идентификатор
     * @return true если запись удалена
     */
    boolean deleteRecord(Long id);
    /**
     * Находит сущность по ID.
     * @param id идентификатор
     * @return Optional с найденной сущностью
     */
    Optional<BaseEntity> getRecordById(Long id);
    /**
     * Возвращает все сущности из источника.
     * @return список сущностей
     */
    List<BaseEntity> getAllRecords();
}