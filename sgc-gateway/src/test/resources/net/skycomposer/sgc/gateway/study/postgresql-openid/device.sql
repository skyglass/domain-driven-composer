select 'user ' || current_user;
select 'read ' || count(*) from granted;
select count(*) from withheld;
