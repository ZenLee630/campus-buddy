select 'sessions', count(*) from focus_session;
select id,kind,plannedMin,result,expGain,createdAt from focus_session order by id;
select 'pet', level,exp,mood,streakDays,lastCheckinDate,roundCount from pet_state;
