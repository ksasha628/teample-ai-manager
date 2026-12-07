package com.teample.repository;
import com.teample.entity.ServiceAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface ServiceAccountRepository extends JpaRepository<ServiceAccount, String> {
    List<ServiceAccount> findByStatus(String status);
}
