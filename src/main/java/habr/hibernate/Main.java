package ru.habr.hibernate.example;

import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.Transaction;
import org.hibernate.cfg.Configuration;

public class Main {

    public static void main(String[] args) {
        try (SessionFactory sessionFactory =
                     new Configuration().configure().buildSessionFactory()) {

            Session session = sessionFactory.getCurrentSession();
            Transaction transaction = session.beginTransaction();

            Integer result = session.createNativeQuery(
                    "SELECT 1", Integer.class
            ).getSingleResult();

            transaction.commit();

            System.out.println("Успех! Ответ: " + result);
        }
    }
}