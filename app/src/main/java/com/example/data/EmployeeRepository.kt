package com.example.data

import kotlinx.coroutines.flow.Flow

class EmployeeRepository(private val employeeDao: EmployeeDao) {
    val allEmployees: Flow<List<Employee>> = employeeDao.getAllEmployees()
    val settings: Flow<AppSettings?> = employeeDao.getSettingsFlow()

    suspend fun insertEmployee(employee: Employee): Long {
        return employeeDao.insertEmployee(employee)
    }

    suspend fun updateEmployee(employee: Employee) {
        employeeDao.updateEmployee(employee)
    }

    suspend fun deleteEmployee(employee: Employee) {
        employeeDao.deleteEmployee(employee)
    }

    suspend fun clearAllEmployees() {
        employeeDao.clearAllEmployees()
    }

    suspend fun saveSettings(settings: AppSettings) {
        employeeDao.saveSettings(settings)
    }

    suspend fun getSettingsDirect(): AppSettings? {
        return employeeDao.getSettingsDirect()
    }
}
