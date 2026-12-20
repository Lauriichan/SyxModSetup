package me.lauriichan.maven.syxmodsetup;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;

public final class SQLiteAccessor implements AutoCloseable {
    
    private final Connection connection;
    private final DSLContext context;
    
    public SQLiteAccessor(Path sqlitePath) throws SQLException {
        this.connection = DriverManager.getConnection("jdbc:sqlite:file:%s?mode=ro".formatted(sqlitePath.toAbsolutePath()));
        this.context = DSL.using(connection, SQLDialect.SQLITE);
    }
    
    public DSLContext ctx() {
        return context;
    }

    @Override
    public void close() throws Exception {
        connection.close();
    }

}
