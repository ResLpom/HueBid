/* ACC profile: allow OTP purpose PHONE_CHANGE. Existing OTP rows are preserved. */
IF OBJECT_ID(N'dbo.NHATKYOTP', N'U') IS NOT NULL
BEGIN
    IF EXISTS (
        SELECT 1 FROM sys.check_constraints
        WHERE name = N'CK_NHATKYOTP_MucDich'
          AND parent_object_id = OBJECT_ID(N'dbo.NHATKYOTP')
    )
        ALTER TABLE dbo.NHATKYOTP DROP CONSTRAINT CK_NHATKYOTP_MucDich;

    ALTER TABLE dbo.NHATKYOTP WITH CHECK
        ADD CONSTRAINT CK_NHATKYOTP_MucDich
        CHECK (MucDich IN ('REGISTRATION', 'LOGIN', 'PHONE_CHANGE'));
END;
GO
