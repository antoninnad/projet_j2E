package fr.cytech.projetj2e.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fr.cytech.projetj2e.exception.ResourceNotFoundException;
import fr.cytech.projetj2e.repository.CompanyRepository;

@Service
@Transactional
public class PlatformCompanyDeletionService {

    private final CompanyRepository companies;
    private final JdbcTemplate jdbc;
    private final CompanyStorage storage;

    public PlatformCompanyDeletionService(CompanyRepository companies, JdbcTemplate jdbc, CompanyStorage storage) {
        this.companies = companies;
        this.jdbc = jdbc;
        this.storage = storage;
    }

    public void delete(Long companyId) {
        var company = companies.findById(companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Entreprise introuvable."));

        jdbc.update("""
                delete from logs
                where company_id = ? or actor_id in (select id from users where company_id = ?)
                """, companyId, companyId);
        jdbc.update("""
                delete from chat_messages
                where conversation_id in (
                    select id from conversations
                    where company_id = ?
                       or participant_a_id in (select id from users where company_id = ?)
                       or participant_b_id in (select id from users where company_id = ?)
                )
                or sender_id in (select id from users where company_id = ?)
                """, companyId, companyId, companyId, companyId);
        jdbc.update("""
                delete from conversations
                where company_id = ?
                   or participant_a_id in (select id from users where company_id = ?)
                   or participant_b_id in (select id from users where company_id = ?)
                """, companyId, companyId, companyId);
        jdbc.update("""
                delete from favorites
                where user_id in (select id from users where company_id = ?)
                   or node_id in (select id from nodes where company_id = ?)
                """, companyId, companyId);
        jdbc.update("""
                delete from node_contributors
                where node_id in (select id from nodes where company_id = ?)
                   or user_id in (select id from users where company_id = ?)
                """, companyId, companyId);
        jdbc.update("update nodes set parent_id = null where company_id = ?", companyId);
        jdbc.update("delete from files where id in (select id from nodes where company_id = ?)", companyId);
        jdbc.update("delete from folders where id in (select id from nodes where company_id = ?)", companyId);
        jdbc.update("delete from nodes where company_id = ?", companyId);
        jdbc.update("""
                delete from memberships
                where user_id in (select id from users where company_id = ?)
                   or department_id in (select id from departments where company_id = ?)
                """, companyId, companyId);
        jdbc.update("delete from user_profiles where user_id in (select id from users where company_id = ?)", companyId);
        jdbc.update("delete from departments where company_id = ?", companyId);
        jdbc.update("delete from users where company_id = ?", companyId);
        jdbc.update("delete from companies where id = ?", companyId);

        storage.deleteCompanyAfterCommit(company.getId());
    }
}
